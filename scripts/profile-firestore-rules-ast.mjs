#!/usr/bin/env node
/**
 * Profiles compiled Firestore Rules AST sizes per function and per match rule block,
 * plus reports repeated string literals and identifier byte weights.
 */
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { execFileSync } from "node:child_process";

const RULES_PATH = path.resolve(process.argv[2] || "firestore.rules");

function findEmulatorJar() {
  const searchDirs = [
    process.env.FIREBASE_EMULATORS_PATH,
    "/opt/firebase-emulators",
    path.join(os.homedir(), ".cache", "firebase", "emulators"),
  ].filter(Boolean);
  for (const dir of searchDirs) {
    if (!fs.existsSync(dir)) continue;
    const jars = fs
      .readdirSync(dir)
      .filter((f) => /^cloud-firestore-emulator-.*\.jar$/i.test(f))
      .sort()
      .reverse();
    if (jars.length > 0) return path.join(dir, jars[0]);
  }
  throw new Error("Could not find cloud-firestore-emulator-*.jar");
}

const JAVA_SOURCE = `
import com.google.firebase.rules.lang.FirebaseRulesProtoCompiler;
import com.google.firebase.rules.lang.common.FirebaseRulesLangOptions;
import com.google.firebase.rules.v1.Source;
import com.google.firebase.rules.v1.File;
import com.google.firebase.rules.v1.Issue;
import com.google.firebase.rules.runtime.v1.RulesetAst;
import com.google.firebase.rules.runtime.v1.ServiceRule;
import com.google.firebase.rules.runtime.v1.MatchRule;
import com.google.firebase.rules.runtime.v1.Function;
import com.google.firebase.rules.runtime.v1.Path;
import com.google.protobuf.Descriptors.FieldDescriptor;
import com.google.protobuf.Message;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

public class RulesAstProfile {
    @SuppressWarnings("unchecked")
    static <T extends Message> T stripMeta(T msg) {
        Message.Builder b = msg.toBuilder();
        for (FieldDescriptor fd : msg.getDescriptorForType().getFields()) {
            String name = fd.getName();
            if (name.equals("source_position") || name.equals("file_metadata")) {
                b.clearField(fd);
                continue;
            }
            if (fd.getJavaType() == FieldDescriptor.JavaType.MESSAGE) {
                if (fd.isRepeated()) {
                    int n = b.getRepeatedFieldCount(fd);
                    for (int i = 0; i < n; i++) {
                        Message item = (Message) b.getRepeatedField(fd, i);
                        b.setRepeatedField(fd, i, stripMeta(item));
                    }
                } else if (b.hasField(fd)) {
                    Message sub = (Message) b.getField(fd);
                    b.setField(fd, stripMeta(sub));
                }
            }
        }
        return (T) b.build();
    }

    static String pathLabel(MatchRule m) {
        StringBuilder sb = new StringBuilder();
        for (Path.PathSegment seg : m.getPath().getSegmentsList()) {
            sb.append("/");
            switch (seg.getKindCase()) {
                case EXPRESSION: sb.append(seg.getExpression().getLiteral().getStringValue()); break;
                case CAPTURE: sb.append("{").append(seg.getCapture().getName()).append("}"); break;
                case GLOB_CAPTURE: sb.append("{").append(seg.getGlobCapture().getName()).append("=**}"); break;
                default: sb.append("?"); break;
            }
        }
        return sb.toString();
    }

    static void collect(MatchRule m, String prefix, List<String[]> fns, List<String[]> matches) {
        String full = prefix + pathLabel(m);
        int selfSize = m.getSerializedSize();
        for (Function f : m.getFunctionsList()) {
            fns.add(new String[]{f.getId().getName(), String.valueOf(f.getSerializedSize()), full});
        }
        int childrenSize = 0;
        for (MatchRule sub : m.getMatchRulesList()) {
            childrenSize += sub.getSerializedSize();
            collect(sub, full, fns, matches);
        }
        int fnSize = 0;
        for (Function f : m.getFunctionsList()) fnSize += f.getSerializedSize();
        int ownRulesSize = selfSize - childrenSize - fnSize;
        matches.add(new String[]{full, String.valueOf(selfSize), String.valueOf(ownRulesSize), String.valueOf(m.getPermissionsCount())});
    }

    public static void main(String[] args) throws Exception {
        String rulesPath = args[0];
        String content = Files.readString(Paths.get(rulesPath));
        Source src = Source.newBuilder()
            .addFiles(File.newBuilder().setName(rulesPath).setContent(content))
            .build();
        var compiler = FirebaseRulesProtoCompiler.createStandalone(
            FirebaseRulesLangOptions.builder().allowTernaryOperator(true).build()
        );
        var res = compiler.compile(src);
        int errs = 0;
        for (Issue issue : res.getIssues()) {
            if (issue.getSeverity() == Issue.Severity.ERROR) errs++;
        }
        RulesetAst ast = res.getRulesetAst();
        RulesetAst stripped = stripMeta(ast);
        List<String[]> fns = new ArrayList<>();
        List<String[]> matches = new ArrayList<>();
        for (Function f : stripped.getFunctionsList()) {
            fns.add(new String[]{f.getId().getName(), String.valueOf(f.getSerializedSize()), "<root>"});
        }
        for (ServiceRule sr : stripped.getServiceRulesList()) {
            for (Function f : sr.getFunctionsList()) {
                fns.add(new String[]{f.getId().getName(), String.valueOf(f.getSerializedSize()), "<service>"});
            }
            for (MatchRule m : sr.getMatchRulesList()) {
                collect(m, "", fns, matches);
            }
        }
        int totalFnBytes = fns.stream().mapToInt(a -> Integer.parseInt(a[1])).sum();
        int totalMatchOwnBytes = matches.stream().mapToInt(a -> Integer.parseInt(a[2])).sum();
        System.out.println("SUMMARY source=" + content.getBytes("UTF-8").length + " fullAst=" + ast.getSerializedSize() + " strippedAst=" + stripped.getSerializedSize() + " functions=" + fns.size() + " fnBytes=" + totalFnBytes + " matchBlocks=" + matches.size() + " matchOwnBytes=" + totalMatchOwnBytes + " errors=" + errs);
        fns.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
        System.out.println("TOP_FUNCTIONS");
        for (int i = 0; i < Math.min(30, fns.size()); i++) {
            String[] f = fns.get(i);
            System.out.println("  " + f[1] + " B  " + f[0] + "  (" + f[2] + ")");
        }
        matches.sort((a, b) -> Integer.compare(Integer.parseInt(b[2]), Integer.parseInt(a[2])));
        System.out.println("TOP_MATCH_BLOCKS_BY_OWN_BYTES");
        for (int i = 0; i < Math.min(35, matches.size()); i++) {
            String[] m = matches.get(i);
            System.out.println("  own=" + m[2] + " B (total=" + m[1] + " B, perms=" + m[3] + ")  " + m[0]);
        }
    }
}
`;

const jarPath = findEmulatorJar();
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "rules-ast-profile-"));
try {
  const javaFile = path.join(tmpDir, "RulesAstProfile.java");
  fs.writeFileSync(javaFile, JAVA_SOURCE, "utf8");
  execFileSync("javac", ["-proc:none", "-cp", jarPath, javaFile], { stdio: "inherit" });
  const out = execFileSync(
    "java",
    ["-cp", `${tmpDir}${path.delimiter}${jarPath}`, "RulesAstProfile", RULES_PATH],
    { encoding: "utf8" }
  );
  console.log(out);
} finally {
  fs.rmSync(tmpDir, { recursive: true, force: true });
}
