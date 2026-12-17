# DSB Voice

DSB Voice is an Android accessibility voice assistant prototype with large controls and screen-reader-friendly labels.

## Features
- Speech-to-text using Android speech recognition
- Text-to-speech playback with adjustable speech speed and pitch
- Accessibility service that announces accessibility focus, clicks, window changes, and notification event text
- Read Current Screen command that reads available on-screen labels and text
- Screen-reading on/off switch inside the app
- Spoken commands: "read screen", "stop reading", "start reading", "turn screen reading off", and "open accessibility settings"
- Scroll-event reading to announce visible screen content after scrolling
- Repeated announcement filtering to reduce duplicate speech

## Set up screen reading
1. Open DSB Voice.
2. Turn on the DSB Voice screen-reading switch.
3. Choose **Set up screen reading**.
4. In Android Accessibility settings, select DSB Voice and enable the service.

Android displays a sensitive-permission warning because accessibility services can observe screen content. Enable it only if you understand and want this behavior. The app's screen-reading code processes text on-device and does not send screen text to a server.

If TalkBack is also enabled, both services may still speak some of the same content. DSB Voice filters repeated announcements and avoids ordinary input-focus events, but Android does not provide a reliable way for one accessibility service to silence another. You can turn DSB Voice announcements off with the in-app switch or disable its service in Android settings.

## Build
Open the repository in Android Studio, sync Gradle, and run the app on an Android device. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, and Java 17.

GitHub Actions builds a debug APK on pushes to the main branch. When the build succeeds, download the **dsb-voice-debug-apk** artifact from the workflow run.

## Important limitations
This is an accessibility assistant prototype, not a complete replacement for TalkBack. Screen reading depends on apps exposing accessible text and labels. Voice commands are processed after the user taps **Start listening**; this is not an always-listening wake-word assistant. A signed release APK and Play Store release have not been created.
