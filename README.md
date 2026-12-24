<p align="center"><img src="docs/img/banner-en.jpg" alt="AutoDusk. Falling asleep in front of a video? Your phone notices."></p>

<p align="center">
  <b>Falling asleep in front of a video? Your phone notices.</b><br>
  Android 10 or later · No ads · No account · No Internet permission
</p>

**[Website](https://narvacorp.org/autodusk/)** · **[The story behind it](https://narvacorp.org/narvalog/autodusk/)** · **[Download the beta](https://github.com/narvacorp/autodusk/releases)**

<sub>[Leggi in italiano](README.it.md)</sub>

Video apps keep the screen on. If you fall asleep, they play until morning. And if you wake up at three, start another video and drift off again, it happens all over.

AutoDusk stands guard **for the whole night**, not just for the first time you fall asleep: when you stop touching the screen it slowly lowers sound and light, pauses the video and locks the phone. In the morning it wakes you up.

## A look

<p align="center">
  <img src="docs/img/pannello-en.jpg" width="200" alt="Main panel with the countdown">
  <img src="docs/img/sveglia-en.jpg" width="200" alt="Weekly alarm times">
  <img src="docs/img/squillo-en.jpg" width="200" alt="Alarm ringing, with Snooze and Dismiss">
  <img src="docs/img/isola-en.jpg" width="200" alt="The AutoDusk countdown in Isola's pill">
</p>

## What it does

- **It fades out.** After 10 minutes without a touch it lowers volume and brightness over 90 seconds, then pauses and locks. You choose both times.
- **One touch cancels everything**, even halfway through.
- **It asks first.** A silent banner, "Are you still watching?", appears just before.
- **Calls come first.** While the phone rings the fade-out waits; if you answer, it is cancelled.
- **Do Not Disturb**, if you want it: during the night window only your starred contacts can ring.
- **A separate alarm:** a time for each day, volume that rises slowly, two big buttons, "Skip tomorrow". You can use it alone or leave it off.

## Works with Isola

If you use [Isola](https://github.com/narvacorp/isola), our Android Home, there is nothing to set up. The pill shows AutoDusk's countdown, and one tap opens it with the **Snooze** and **Stop monitoring** buttons. When the alarm rings, you see it there too. The pill lives on the Home screen only.

AutoDusk works just as well with any other Home.

## Install

1. Download the `.apk` file from [Releases](https://github.com/narvacorp/autodusk/releases).
2. Open it on your phone and, if Android asks, allow installs from that app.
3. Open AutoDusk and follow the setup.
4. Star the contacts who may call you at night.

This is a **beta**, signed with a test key. When the final key arrives you will have to uninstall it and install it again. For the first mornings, keep your usual alarm on too.

**If Accessibility or Notification access are greyed out:** open App info, tap the three dots at the top right and choose "Allow restricted settings". This happens with apps not installed from a store.

## What it asks for, and why

| Permission | What it is for |
|---|---|
| Notifications | Snooze and Stop buttons, warnings |
| Exact alarms | Night window and alarm on time |
| No battery restrictions | Not being suspended at night |
| Display over other apps | The dark veil, and noticing touches |
| Full screen | The alarm over the lock screen |
| Accessibility | Locking the screen and noticing scrolling. **It does not read content** |
| Notification access | Pausing the player |
| Do Not Disturb | Letting only starred contacts ring |

Touches are noticed through a one-pixel window that only knows *that* you touched the screen, not where or what. The app has no permission to use the Internet: nothing leaves your phone.

## What has been tried

| Where | What |
|---|---|
| Motorola edge 60, Android 17 | Fade-out, pause and lock with YouTube, also after a second video; touch that cancels; alarm on a locked phone, snooze and dismiss |
| Emulator only, Android 15 | A call during the fade-out preview; Do Not Disturb with starred contacts; alarm after a restart with the phone never unlocked; the pill in Isola |
| Not tried yet | WhatsApp and WeChat calls; podcasts with the screen off; a whole night's battery use without a cable; Android 10 to 14 |

Other limits are listed, in Italian, in the [open points](docs/superpowers/review-aperti.md).

AutoDusk speaks 26 European languages and follows your phone's. The original texts are in Italian. The others were translated with AI and have not been reviewed by native speakers yet: corrections are welcome.

## For developers

Kotlin and Jetpack Compose. You need JDK 17 or 21 and the Android SDK.

```sh
sh gradlew :app:assemblePersonal        # optimized build for everyday use
sh gradlew :app:testDebugUnitTest       # automated checks
```

The app ends up in `app/build/outputs/apk/personal/`, signed with your debug key. Texts are in `app/src/main/res/values*/strings.xml`. Working notes in `docs/` are in Italian.

## License and credits

AutoDusk is free software under [GPL-3.0](LICENSE): you can use, study and change it; if you redistribute it, the code must stay open. No warranty.

Born as a prototype in AI Studio, then reviewed and rewritten with Claude Code and Codex. Some ideas about its behaviour come from [SleepGuard](https://github.com/OlafDrechsler/SleepGuard) by Olaf Drechsler; the code was written from scratch. The Plus Jakarta Sans and JetBrains Mono fonts follow the SIL Open Font License.

AutoDusk is an independent project, not affiliated with Google, YouTube or Motorola. It is not a medical device.
