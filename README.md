# جوكر العاصمة — 3 تطبيقات (عميل / إدارة / موصل)

مشروع Android واحد (Kotlin + Jetpack Compose) بثلاث نكهات `customer` و`admin` و`driver`
على مشروع Firebase واحد (`joker-capital`).

| النكهة | applicationId | الاسم |
|---|---|---|
| customer | com.jokercapital.delivery.customer | تطبيق العملاء |
| admin | com.jokercapital.delivery.admin | تطبيق الإدارة |
| driver | com.jokercapital.delivery.driver | تطبيق الموصلين |

## 1) إعداد Firebase (مرة واحدة)

1. في Firebase Console > مشروع `joker-capital` > Project settings > أضف **3 تطبيقات Android**
   بالـ package names أعلاه (الثلاثة بالضبط).
2. لكل تطبيق أضف **SHA-1** (و SHA-256): من Android Studio > Gradle > app > Tasks > android > `signingReport`
   (ضروري لتسجيل الدخول برقم الهاتف في تطبيق الموصلين).
3. نزّل `google-services.json` (يحوي التطبيقات الثلاثة) وضعه في `app/google-services.json`.
4. Authentication > Sign-in method: فعّل **Anonymous** (العميل) و **Email/Password** (الإدارة) و **Phone** (الموصل).
   للتجربة بدون رسائل SMS: Phone > Phone numbers for testing (مثلاً `+967771234567` رمز `123456`).
5. أنشئ قاعدة **Firestore** وانشر القواعد:
   `cd firebase && firebase deploy --only firestore:rules`
6. **حساب الإدارة**: أنشئ مستخدماً (Email/Password) من Authentication، ثم في Firestore أنشئ
   وثيقة `admins/<UID هذا المستخدم>` (يكفي حقل أي قيمة، مثل `role: "admin"`).
7. **منتجات**: يمكنك إضافتها من تبويب «المتجر» في تطبيق الإدارة.
8. **الإشعارات** (تتطلب خطة Blaze):
   ```
   cd firebase/functions && npm install && cd ..
   firebase deploy --only functions
   ```
   عدّل `REGION` في `functions/index.js` ليطابق موقع قاعدة Firestore.

## 2) البناء

Android Studio: File > Open > هذا المجلد، ثم Build > Select Build Variant لاختيار النكهة.

سطر الأوامر (ثبّت Gradle 8.7 ثم ولّد الـ wrapper مرة واحدة):
```
gradle wrapper --gradle-version 8.7
./gradlew assembleCustomerDebug
./gradlew assembleAdminDebug
./gradlew assembleDriverDebug
```
الملفات: `app/build/outputs/apk/<flavor>/debug/app-<flavor>-debug.apk`

التثبيت: `adb install -r app/build/outputs/apk/driver/debug/app-driver-debug.apk`

## 3) سير العمل للتجربة
1. العميل يطلب ← إشعار للإدارة (`admin_orders`).
2. الموصل يسجل برقمه ويكتب اسمه ← «قيد المراجعة» + إشعار للإدارة.
3. الإدارة: تبويب الموصلون ← «قبول وتفعيل» ← إشعار للموصل.
4. الإدارة: الطلبات الجديدة ← «اختيار موصل وتحويل الطلب» ← إشعار لهذا الموصل فقط.
5. العميل يرى بطاقة الموصل مع زر الاتصال؛ الموصل يحدّث الحالة (في الطريق ← تم التسليم).

## ملاحظات أمان
- الموصل لا يستطيع اعتماد نفسه ولا قراءة طلب غير مسند إليه (مفروض في `firestore.rules` وليس في التطبيق فقط).
- إشعارات الـ topics ليست سرية؛ لا تضع بيانات حساسة في نص الإشعار.
