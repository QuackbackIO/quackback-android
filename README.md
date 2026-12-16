# Quackback Android SDK

Embed the [Quackback](https://quackback.io) feedback widget in your Android app with a floating launcher button or programmatic open/close.

## Requirements

- Android API 24+
- AndroidX, with the widget opened from a `FragmentActivity` (for example `AppCompatActivity`)

## Installation

The SDK is published through [JitPack](https://jitpack.io). Add the repository in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Then add the dependency to your module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.QuackbackIO:quackback-android:0.1.0")
}
```

## Quick start

### 1. Configure in your Application class

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Quackback.configure(
            context = this,
            config = QuackbackConfig(instanceUrl = "https://feedback.yourapp.com")
        )
    }
}
```

### 2. Identify the signed-in user

```kotlin
Quackback.identify(ssoToken = tokenFromYourBackend)
```

Visitors who are not identified use the widget anonymously, and are asked for an email the first time they post.

### 3. Show the floating launcher button

```kotlin
// In your Activity (or once, after configure)
Quackback.showLauncher()
```

### 4. Open programmatically

```kotlin
Quackback.open()                                                                      // home
Quackback.open(view = OpenView.NEW_POST, title = "Bug: crash on save", board = "bugs") // new-post form
Quackback.open(view = OpenView.CHANGELOG)                                             // changelog
```

`title` and `board` apply to `OpenView.NEW_POST`. `board` is a board slug.

## Identifying users

Identification is verified: the widget only accepts a JWT signed by your backend. Sign it with HS256 using the widget secret from **Admin > Settings > Widget**, with these claims:

| Claim | Required | Description |
|---|---|---|
| `sub` (or `id`) | yes | Your user ID |
| `email` | yes | The user's email |
| `exp` | yes | Expiry, in seconds since the epoch. Some older workspaces still accept tokens without it. |
| `name` | no | Display name |
| `avatarURL` | no | Avatar image URL |

Mint a fresh token when you call `identify`: the widget starts loading in the background straight away and sends the token as soon as it is ready. Keep the widget secret on your server. Never ship it in your app. See the [Identify users guide](https://quackback.io/docs/widget/identify-users) for server examples.

To learn whether identification worked, listen for `IDENTIFY`:

```kotlin
Quackback.on(QuackbackEvent.IDENTIFY) { data ->
    if (data["success"] != true) Log.w("Quackback", "Identify failed: ${data["error"]}")
}
```

You can also pass the token when configuring:

```kotlin
Quackback.configure(this, config, identity = Identity.SsoToken(tokenFromYourBackend))
```

## API

Every method can be called from any thread: the work runs on the main thread, in the order the calls were made on each thread. Call `configure` first; other calls made before it are ignored. Calls made before the widget has loaded are sent once it is ready, and if the widget cannot load (offline, for example) it tries again the next time the panel opens. `open()` and `showLauncher()` called before an activity is showing (in `onCreate`, for example) take effect when it resumes, and the launcher follows the user from activity to activity until `hideLauncher()`.

| Method | Description |
|---|---|
| `configure(context, config, identity?)` | Initialize the SDK, optionally identifying the user in the same call. Call once in `Application.onCreate()`. |
| `identify(ssoToken)` | Identify the current user with a token signed by your backend. |
| `identify()` | Start an anonymous session explicitly. |
| `logout()` | Clear the current user identity. |
| `metadata(patch)` | Attach session metadata (`Map<String, String?>`) to feedback. Updates the keys passed and keeps the others; `null` removes a key. Call after `configure`. |
| `open(view?, title?, board?)` | Open the feedback panel. The activity must be a `FragmentActivity`. |
| `close()` | Close the feedback panel. |
| `showLauncher()` | Show the floating launcher button, on the current activity and the ones after it. |
| `hideLauncher()` | Remove the floating launcher button. |
| `on(event, handler)` | Subscribe to an event. Returns an `EventToken`. |
| `off(token)` | Unsubscribe using the token returned by `on`. |
| `destroy()` | Tear down all SDK state. |

## QuackbackConfig

| Property | Type | Default | Description |
|---|---|---|---|
| `instanceUrl` | `String` | required | Base URL of your Quackback instance. |
| `placement` | `QuackbackPosition` | `BOTTOM_RIGHT` | Position of the launcher button: `BOTTOM_RIGHT` or `BOTTOM_LEFT`. |
| `locale` | `String?` | `null` | BCP 47 locale tag to override the widget language (e.g. `"fr"`). |

The widget's colors and light or dark mode come from your widget settings in Quackback.

## Metadata

```kotlin
Quackback.metadata(mapOf("page" to "/settings", "app_version" to "2.4.1"))
// Pass null to remove a key:
Quackback.metadata(mapOf("page" to null))
```

## Events

Listeners run on the main thread.

| Event | Payload keys | Description |
|---|---|---|
| `READY` | none | The widget has loaded. |
| `IDENTIFY` | `success`, `user`, `anonymous`, `error` | Result of `identify` or `logout`. |
| `VOTE` | `postId`, `voted`, `voteCount` | The user voted or removed a vote. |
| `POST_CREATED` | `id`, `title`, `board` (`id`, `name`, `slug`), `statusId` | The user posted new feedback. |
| `COMMENT_CREATED` | `postId`, `commentId`, `parentId` | The user commented on a post. |
| `EMAIL_SUBMITTED` | `email` | An anonymous user gave their email. |
| `NAVIGATE` | `url` | The widget opened an external link. The SDK opens it in the browser. |
| `CLOSE` | none | The user closed the panel. The panel dismisses automatically. |

```kotlin
val token = Quackback.on(QuackbackEvent.POST_CREATED) { data ->
    Log.i("Quackback", "New post: ${data["title"]}")
}

// Later, to unsubscribe:
Quackback.off(token)
```

## License

MIT
