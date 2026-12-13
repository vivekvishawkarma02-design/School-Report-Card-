# School Guide: Adding & Managing Bus Drivers and Helpers (`DRIVER` / `HELPER`)
# स्कूल गाइड: बस ड्राइवर और हेल्पर जोड़ना व हटाना

This guide explains how a **School Owner** adds, links, and removes bus drivers and helpers cleanly while keeping all school records private.

---

## English Guide

### 1. How a Driver or Helper Joins Your School
- **Option A — Join Request (recommended):** Share your organisation code (`@your-code`) with the driver/helper. In the **School Transport** app, they sign in with Google and send a join request.
- **Option B — One-Time Invite Code:** In **Members → Invites → Create Invite Code**, choose **Driver** or **Helper**, generate the code, and share it with the driver/helper.

### 2. Approving a Driver or Helper (Owner)
1. Open **Manage → Members & Access → Pending Requests**.
2. Tap **Approve** on the driver/helper's request.
3. Select the **Driver** (`ड्राइवर`) or **Helper** (`हेल्पर`) role.
   - You will see the note: *"Driver/Helper can only use the School Transport app."*
   - School modules and school selection are automatically hidden and locked to **No access (`NONE`)** — drivers and helpers can never view or edit students, marks, fees, attendance, or teachers.
4. Tap **Approve & Grant Access**.

### 3. Linking a Driver or Helper to a Bus
1. Open **Manage → Transport → Routes / Buses**.
2. Tap **Driver link** on the bus card and generate a single-use 7-day bus link code (`<orgId>~<CODE>`).
3. Share that link code with the approved driver/helper so they can link their phone to that bus in the **School Transport** app (up to 2 linked accounts per bus, e.g., 1 Driver + 1 Helper).
4. In **Members & Access**, use the **Transport (Driver/Helper)** filter chip to view all transport staff and how many buses each person is linked to.

### 4. What Happens If a Driver Opens the Main School App?
- They immediately see a full-screen **Use the School Transport App** notice with their school name and a **Sign Out** button (plus **Switch Organisation** if they belong to another school).
- Zero school data is loaded or synced onto their phone.

### 5. Removing a Driver or Helper (Immediate Cutoff)
- Open **Members & Access**, filter by **Transport (Driver/Helper)**, and tap **Remove** on the person's card.
- **Instant effect:** The moment their membership is removed, Firestore rules block **all** live bus updates, boarding marks, trip history writes, bus summary reads, and new link-code redemptions — even if their UID is still listed on a bus.
- For clean records, you can also open the bus's **Driver link** dialog and remove the old linked slot (or the driver can self-unlink).

---

## हिंदी गाइड (Hindi)

### 1. ड्राइवर या हेल्पर स्कूल से कैसे जुड़ेंगे?
- **तरीका 1 — जॉइन रिक्वेस्ट (सुझाया गया):** अपना स्कूल कोड (`@your-code`) ड्राइवर/हेल्पर को दें। वे **School Transport** ऐप में Google से लॉगिन करके जॉइन रिक्वेस्ट भेजेंगे।
- **तरीका 2 — इनवाइट कोड:** **Members → Invites → Create Invite Code** में जाकर **ड्राइवर (Driver)** या **हेल्पर (Helper)** चुनकर कोड बनाएँ और शेयर करें।

### 2. रिक्वेस्ट स्वीकार करना (स्कूल ओनर)
1. **Manage → Members & Access → Pending Requests** खोलें।
2. ड्राइवर या हेल्पर की रिक्वेस्ट पर **Approve** दबाएँ।
3. रोल में **ड्राइवर (Driver)** या **हेल्पर (Helper)** चुनें।
   - स्क्रीन पर संदेश दिखेगा: *"ड्राइवर/हेल्पर केवल School Transport ऐप का उपयोग कर सकते हैं।"*
   - सभी स्कूल मॉड्यूल (छात्र, फीस, मार्क्स, हाजिरी, टीचर) अपने-आप बंद रहेंगे।
4. **Approve & Grant Access** दबाएँ।

### 3. बस से लिंक करना
1. **Manage → Transport → Routes / Buses** खोलें।
2. बस कार्ड पर **ड्राइवर लिंक (Driver link)** दबाएँ और 7 दिन का सिंगल-यूज़ कोड बनाएँ।
3. कोड ड्राइवर/हेल्पर को भेजें ताकि वे **School Transport** ऐप में अपनी बस लिंक कर सकें (एक बस पर अधिकतम 2 लोग, जैसे 1 ड्राइवर + 1 हेल्पर)।
4. **Members & Access** में **ट्रांसपोर्ट (ड्राइवर/हेल्पर)** फ़िल्टर से सभी ड्राइवर/हेल्पर और उनकी लिंक्ड बसों की संख्या देख सकते हैं।

### 4. अगर ड्राइवर मुख्य School Report Card ऐप खोल ले?
- उन्हें तुरंत **School Transport ऐप का उपयोग करें** वाली स्क्रीन दिखेगी और स्कूल का कोई भी डेटा उनके फ़ोन पर लोड नहीं होगा।

### 5. ड्राइवर या हेल्पर को हटाना (तुरंत बंद)
- **Members & Access** में **ट्रांसपोर्ट (ड्राइवर/हेल्पर)** फ़िल्टर चुनें और सदस्य कार्ड पर **Remove** दबाएँ।
- हटते ही उनकी लाइव बस लोकेशन, बोर्डिंग मार्क्स, ट्रिप हिस्ट्री, बस लिस्ट और नए कोड रिडीम करने की अनुमति **तुरंत बंद** हो जाएगी।
