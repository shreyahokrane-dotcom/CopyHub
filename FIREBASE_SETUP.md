# Firebase setup

1. Create a Firebase Android app with package name `com.example.universalcopy`.
2. Download `google-services.json` and place it in the `app/` directory.
3. In Firebase Authentication, enable the **Anonymous** sign-in provider.
4. Create a Cloud Firestore database.
5. Publish the rules in `firestore.rules` from the Firebase console, or run:

   ```shell
   firebase deploy --only firestore:rules
   ```

After setup, enter the same room code on each device. Text shared to CopyBloom from
another Android app is placed in the composer automatically. Sending it stores it in
Firestore, and all devices connected to that code receive it in real time.
