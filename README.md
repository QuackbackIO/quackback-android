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
    implementation("com.github.QuackbackIO.quackback-android:quackback:0.1.0")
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
// In your Activity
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
| `sub` | yes | Your user ID |
| `email` | yes | The user's email |
| `exp` | yes | Expiry, in seconds since the epoch |
| `name` | no | Display name |
| `avatarURL` | no | Avatar image URL |

Keep the widget secret on your server. Never ship it in your app. See the [Identify users guide](https://quackback.io/docs/widget/identify-users) for server examples.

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

Call these from the main thread. Calls made before the panel first opens are queued and sent, in order, once the widget has loaded.

| Method | Description |
|---|---|
| `configure(context, config, identity?)` | Initialize the SDK, optionally identifying the user in the same call. Call once in `Application.onCreate()`. |
| `identify(ssoToken)` | Identify the current user with a token signed by your backend. |
| `identify()` | Start an anonymous session explicitly. |
| `logout()` | Clear the current user identity. |
| `metadata(patch)` | Attach session metadata (`Map<String, String?>`) to feedback. Updates the keys passed and keeps the others; `null` removes a key. |
| `open(view?, title?, board?)` | Open the feedback panel. |
| `close()` | Close the feedback panel. |
| `showLauncher()` | Install the floating launcher button on the current activity. |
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
| `POST_CREATED` | `id`, `title`, `board`, `statusId` | The user posted new feedback. |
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
