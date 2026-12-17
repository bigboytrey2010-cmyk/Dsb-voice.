# DSB Voice

DSB Voice is an Android accessibility assistant prototype. It is being developed with large controls and screen-reader-friendly labels.

## Current prototype features
- Speech-to-text input using Android speech recognition
- Text-to-speech playback of recognized words
- Adjustable speech speed and pitch
- Optional Android Accessibility Service that speaks accessibility-focused items, selected screen changes, and notification event text
- Setup button that opens Android Accessibility settings

## Important accessibility permission
To use screen reading, open DSB Voice and choose **Set up screen reading**. In Android Accessibility settings, select **DSB Voice Screen Reader** and turn it on. Android will show a sensitive-permission warning because accessibility services can observe screen content. Enable it only if you understand and want this behavior. The current prototype processes announcements on-device and contains no code to send screen text to a server.

If you already use TalkBack, DSB Voice may speak at the same time and cause duplicate announcements. You can turn DSB Voice off again from Android Accessibility settings.

## Build
Open the repository in Android Studio, sync Gradle, and run the app on an Android device. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, and Java 17 for the build.

A GitHub Actions workflow is included at `.github/workflows/android.yml`. It builds a debug APK on pushes to the main branch and can publish the APK as a workflow artifact when the workflow succeeds. The workflow installs Android platform-tools, API 35, and build-tools 35.0.0.

## Current limitations
This is an early prototype, not a finished screen reader. It currently announces accessibility focus, view focus/click, window changes, and notification event text; it does not yet provide full swipe-based focus navigation, a dedicated notification-listener feature, or a signed release APK.
