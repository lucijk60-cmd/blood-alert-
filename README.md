# ব্লাড ডোনার অ্যালার্ট (Blood Donor Alert) 🩸

জরুরি রক্তের প্রয়োজনে রক্তদাতা ও গ্রহীতাদের দ্রুত সংযুক্ত করার জন্য একটি ওপেন-সোর্স, পূর্ণাঙ্গ ও মোবাইল-ফার্স্ট অ্যান্ড্রয়েড অ্যাপ্লিকেশন।

![Android CI](https://github.com/YOUR_USERNAME/BloodDonorAlert/actions/workflows/android-ci.yml/badge.svg)
![Android Release](https://github.com/YOUR_USERNAME/BloodDonorAlert/actions/workflows/android-release.yml/badge.svg)

---

## 🌟 মূল বৈশিষ্ট্যসমূহ (Key Features)

1. **জরুরি রক্তের আবেদন (Emergency Blood Request)**:
   - অতি সাধারণ ও সহজে পূরণযোগ্য বাংলা ফরম।
   - রোগীর নাম, রক্তের ৮টি গ্রুপের যেকোনোটি নির্বাচন, ব্যাগের সংখ্যা, কারণ ও সরাসরি হোয়াটসঅ্যাপ নম্বর।
   - ভুল তথ্য রোধে সাবমিটের পূর্বে নিশ্চিতকরণ প্রিভিউ স্ক্রিন।
2. **প্রকৃত ৩০ কিলোমিটার রিয়েল অ্যালার্ট (30-km Haversine Emergency System)**:
   - জিপিএস হ্যাভারসাইন অ্যালগরিদমের মাধ্যমে রক্তদাতা ও রোগীর মধ্যকার সঠিক দূরত্ব নির্ণয়।
   - চিকিৎসাবিজ্ঞানসম্মত রক্তের গ্রুপ সামঞ্জস্যতা (Compatibility) যাচাই করে শুধুমাত্র উপযুক্ত ও নিকটস্থ রক্তদাতাদের ডিভাইসে হাই-প্রায়োরিটি নোটিফিকেশন প্রেরণ।
3. **সরাসরি হোয়াটসঅ্যাপে যোগাযোগ (Instant WhatsApp Contact)**:
   - প্রতিটি আবেদনের সাথে ওয়ান-ট্যাপ “WhatsApp-এ যোগাযোগ” বাটন, যাতে প্রাক-প্রস্তুত তথ্যসহ অবিলম্বে চ্যাট শুরু করা যায়।
4. **রক্তদানের পর স্বাস্থ্য পরামর্শ (Gemini Donor Health Chat)**:
   - গুগল জেমিনাই এআই (`gemini-3.8-flash`) চালিত বাংলা স্বাস্থ্য ও পুষ্টি সহায়ক।
   - রক্তদানের পর বিশ্রাম, আয়রনসমৃদ্ধ খাবার (মসুর ডাল, শাকসবজি, কলিজা, মাংস), ভিটামিন-সি শোষণ এবং শারীরিক যত্ন সম্পর্কিত নির্ভরযোগ্য পরামর্শ।
5. **আধুনিক মেটেরিয়াল ৩ ডিজাইন (Material 3 Red & White Theme)**:
   - রক্তদান থিমের সাথে সামঞ্জস্যপূর্ণ ক্লিন লাল ও সাদা রঙের ইন্টারফেস।
   - রেসপনসিভ ও কাস্টম অ্যাডাপ্টিভ লঞ্চার আইকন।

---

## 🚀 গিটহাব অ্যাকশনস সিআই/সিডি (GitHub Actions CI/CD)

এই রিপোজিটরিতে দুটি স্বয়ংক্রিয় গিটহাব অ্যাকশনস ওয়ার্কফ্লো যুক্ত করা হয়েছে:

### ১. `android-ci.yml` (কন্টিনিউয়াস ইন্টিগ্রেশন)
- **ট্রিগার**: `main`, `master`, বা `develop` ব্রাঞ্চে কোনো কোড `push` বা `pull_request` হলে।
- **কাজ**:
  - জাভা ১৭ ও গ্র্যাডল ক্যাশিং সেটআপ।
  - স্বয়ংক্রিয় ইউনিট ও সিকিউরিটি রুলস টেস্ট রান (`./gradlew testDebugUnitTest`)।
  - ডিবাগ এপিকে (`assembleDebug`) তৈরি করা।
  - বিল্ড শেষে সরাসরি ডাউনলোডযোগ্য **Debug APK** গিটহাব অ্যাকশনস আর্টিফ্যাক্টে আপলোড করা।

### ২. `android-release.yml` (কন্টিনিউয়াস ডেলিভারি ও রিলিজ)
- **ট্রিগার**: নতুন কোনো ভার্সন ট্যাগ পুশ করলে (যেমন: `git tag v1.0.0 && git push origin v1.0.0`) অথবা Actions ট্যাব থেকে `workflow_dispatch` এর মাধ্যমে ম্যানুয়ালি চালালে।
- **কাজ**:
  - সাইনড রিলিজ এপিকে (`assembleRelease`) এবং গুগল প্লে স্টোর বান্ডেল (`bundleRelease`) তৈরি করা।
  - প্রতিটি ফাইলের SHA-256 চেকসাম তৈরি।
  - সরাসরি **GitHub Releases** পেজে নতুন রিলিজ তৈরি করে এপিকে ও এএবি ফাইল এটাচ করে দেওয়া।

---

## 🔐 গিটহাব সিক্রেটস কনফিগারেশন (GitHub Secrets Setup)

গিটহাব রিপোজিটরির **Settings > Secrets and variables > Actions > Repository secrets**-এ নিচের সিক্রেটগুলো যোগ করুন:

| Secret Name | বিবরণ | ঐচ্ছিক/আবশ্যক |
|---|---|---|
| `GEMINI_API_KEY` | Google AI Studio থেকে প্রাপ্ত এআই এপিআই কী | স্বাস্থ্য চ্যাটবটের জন্য আবশ্যক |
| `RELEASE_KEYSTORE_BASE64` | আপনার রিলিজ Keystore (.jks) ফাইলের Base64 স্ট্রিং | প্রোডাকশন সাইনিং এর জন্য |
| `STORE_PASSWORD` | Keystore এর পাসওয়ার্ড | প্রোডাকশন সাইনিং এর জন্য |
| `KEY_PASSWORD` | Key Alias এর পাসওয়ার্ড | প্রোডাকশন সাইনিং এর জন্য |

> **টিপ (Keystore Base64 রূপান্তর)**:
> আপনার টার্মিনালে রান করুন:
> ```bash
> base64 -w 0 my-upload-key.jks
> ```
> আউটপুট স্ট্রিংটি কপি করে `RELEASE_KEYSTORE_BASE64` এ পেস্ট করুন।

---

## 💻 লোকাল মেশিনে বিল্ড ও ডেভেলপমেন্ট (Local Development)

```bash
# রিপোজিটরি ক্লোন করুন
git clone https://github.com/YOUR_USERNAME/BloodDonorAlert.git
cd BloodDonorAlert

# গ্র্যাডল এক্সিকিউটেবল পারমিশন দিন (লিনাক্স/ম্যাক)
chmod +x gradlew

# ইউনিট টেস্ট রান করুন
./gradlew testDebugUnitTest

# ডিবাগ এপিকে বিল্ড করুন
./gradlew assembleDebug

# আউটপুট এপিকে অবস্থান
# app/build/outputs/apk/debug/app-debug.apk
```

---

## 🛠️ প্রযুক্তিগত কাঠামো (Tech Stack)

- **UI Framework**: Android Jetpack Compose (Kotlin DSL)
- **Design System**: Material Design 3 (M3)
- **Database & Auth**: Google Cloud Firestore & Firebase Auth (via Jetpack Credential Manager)
- **Artificial Intelligence**: Google Gemini API (`models/gemini-3.8-flash`)
- **Location Services**: Google Play Services Location (FusedLocationProviderClient)
- **Networking**: OkHttp 4 / Retrofit
- **Testing**: Robolectric, JUnit 4, Node.js Rules Unit Testing
- **CI/CD**: GitHub Actions, Gradle Wrapper 9.3
