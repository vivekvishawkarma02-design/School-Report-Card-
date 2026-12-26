package com.example.domain

/**
 * Built-in bilingual templates for official A4 school circulars and notice board announcements.
 */
enum class CircularTemplateKind(
    val id: String,
    val chipLabelEn: String,
    val chipLabelHi: String,
    val titleEn: String,
    val titleHi: String,
    val bodyEn: String,
    val bodyHi: String
) {
    HOLIDAY(
        id = "holiday",
        chipLabelEn = "Holiday",
        chipLabelHi = "अवकाश",
        titleEn = "School Holiday Notice",
        titleHi = "विद्यालय अवकाश सूचना",
        bodyEn = "Dear Parents, the school will remain closed on the scheduled holiday date. Regular classes will resume the next working day at normal timing.",
        bodyHi = "प्रिय अभिभावकगण, निर्धारित अवकाश तिथि को विद्यालय बंद रहेगा। अगले कार्यदिवस से नियमित कक्षाएँ पूर्व समय पर संचालित होंगी।"
    ),
    PTM(
        id = "ptm",
        chipLabelEn = "PTM",
        chipLabelHi = "अभिभावक बैठक",
        titleEn = "Parent-Teacher Meeting (PTM) Invitation",
        titleHi = "अभिभावक-शिक्षक बैठक (PTM) सूचना",
        bodyEn = "Dear Parents, a Parent-Teacher Meeting is scheduled to review student progress, attendance, and upcoming assessments. Kindly attend on time.",
        bodyHi = "प्रिय अभिभावकगण, छात्रों की प्रगति, उपस्थिति एवं आगामी परीक्षाओं की समीक्षा हेतु अभिभावक-शिक्षक बैठक आयोजित है। कृपया समय पर पधारें।"
    ),
    EXAM(
        id = "exam",
        chipLabelEn = "Exam Dates",
        chipLabelHi = "परीक्षा तिथि",
        titleEn = "Examination Schedule & Instructions",
        titleHi = "परीक्षा समय-सारिणी एवं आवश्यक निर्देश",
        bodyEn = "Dear Parents & Students, the upcoming term examination timetable has been published. Students must bring their Admit Card and arrive 15 minutes before the bell.",
        bodyHi = "प्रिय अभिभावक एवं छात्र, आगामी परीक्षाओं की समय-सारिणी जारी कर दी गई है। छात्र प्रवेश पत्र के साथ परीक्षा प्रारंभ से 15 मिनट पूर्व उपस्थित हों।"
    ),
    FEE_REMINDER(
        id = "fee",
        chipLabelEn = "Fee Reminder",
        chipLabelHi = "शुल्क सूचना",
        titleEn = "Fee Installment Due Date Reminder",
        titleHi = "शुल्क किस्त एवं बकाया भुगतान सूचना",
        bodyEn = "Dear Parents, kindly clear pending monthly/term fee dues before the due date to avoid late fee charges. You may pay via school UPI or at the office counter.",
        bodyHi = "प्रिय अभिभावकगण, विलंब शुल्क से बचने हेतु कृपया देय तिथि से पूर्व लंबित शुल्क जमा करें। आप स्कूल UPI या कार्यालय काउंटर पर भुगतान कर सकते हैं।"
    ),
    BUS_TIMING(
        id = "bus",
        chipLabelEn = "Bus Timing",
        chipLabelHi = "बस समय",
        titleEn = "School Transport Route & Timing Update",
        titleHi = "स्कूल बस रूट एवं समय सूचना",
        bodyEn = "Dear Parents, students using school transport are requested to report at their designated bus stop 5 minutes before the scheduled pickup time. Track live status in the Parent App.",
        bodyHi = "प्रिय अभिभावकगण, बस सुविधा लेने वाले सभी छात्र निर्धारित समय से 5 मिनट पहले अपने स्टॉप पर पहुँचें। लाइव बस स्थिति पैरेंट ऐप में देखें।"
    ),
    ONLINE_CLASS(
        id = "online_class",
        chipLabelEn = "Online Class",
        chipLabelHi = "ऑनलाइन कक्षा",
        titleEn = "Online Study Group / Live Class Schedule",
        titleHi = "ऑनलाइन अध्ययन समूह / लाइव कक्षा सूचना",
        bodyEn = "Dear Parents & Students, the scheduled study group notes have been published in Class Diary / Homework. Join on time from the Parent App.",
        bodyHi = "प्रिय अभिभावक एवं छात्र, अध्ययन सामग्री क्लास डायरी / होमवर्क में साझा की गई है। समय पर जुड़ें।"
    )
}
