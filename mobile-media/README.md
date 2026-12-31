# Android Full media

The Full distribution includes the Android media library. The Play Store and iOS builds exclude it.

## Building

The touch screens are adapted locally from Nuvio One M. See [MEDIA_CREDITS.md](MEDIA_CREDITS.md) for the source revisions. The shared service engine stays on the account-compatible revision below. The phone app owns its account and profile lifecycle, settings, saved items and download services.

Use the repository's regular Android Full build. The first configuration fetches only MediaServiceCore from the pinned Nuvio One revision. For an offline source checkout pass `-PnuvioOneDir=/path/to/Nuvio-One` with Git HEAD at `54951ad0aca957299fea1d38f13b76e08097ff60`. The checkout must contain the five MediaServiceCore components, including j2v8. Engine build scripts here adapt those modules to Android Gradle Plugin 9 and built-in Kotlin. Never edit a developer-supplied checkout during configuration or compilation.

Aluvio's changes to that engine are in [motor-youtube.patch](motor-youtube.patch). The settings script applies it to a copy of the pinned source in the Gradle cache. When the pin changes, regenerate the patch.

## In Aluvio

YouTube and Music are two tabs of the main menu, connected in `composeApp/src/androidFull/kotlin/com/nuvio/app/features/media/InstallMediaPages.kt`. Each app profile keeps its own linked accounts.

`MobileMedia.Panel` hides video downloads, videos saved on the device and the personal page unless the app passes `download`, `save` and `personal`. Aluvio passes all three. Navidrome and WebDAV have no entry point.

Last.fm needs a personal API key and shared secret, and Drive an OAuth client. They are stored encrypted per profile. Do not put credentials in the repository or APK. Party and download sharing start only on request.

## Lifecycle and privacy

The engine has one active account context. Opening a video session temporarily replaces the online Music context. Closing it restores Music only when the profile still matches. The UI owns its view models. Profile changes close the prior Music runtime and cancel its jobs. The shared preferences and file cleanup follow TV profile naming. The network stack uses provider services. Activation, subscriptions, search, playlists, scrobbling, uploads and streaming depend on provider access and account permissions.

Original authors, licence notices, revision links and the TV implementation history are in [MEDIA_CREDITS.md](MEDIA_CREDITS.md). Android Full packages third-party notices under assets/licenses.
