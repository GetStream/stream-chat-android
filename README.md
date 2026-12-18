# Official Android SDK for [Stream Chat](https://getstream.io/chat/sdk/android/)

<p align="center">
  <a href="https://getstream.io/tutorials/android-chat/">
    <img src="/docs/stream-chat-android-github-cover.png"/>
  </a>
</p>

<p align="center">
  <a href="https://github.com/GetStream/stream-chat-android/actions/workflows/pr-checks.yml?query=branch%3Adevelop+event%3Apush"><img src="https://github.com/GetStream/stream-chat-android/actions/workflows/pr-checks.yml/badge.svg?branch=develop&event=push" /></a>
  <img alt="API" src="https://img.shields.io/badge/API-21%2B-brightgreen.svg?style=flat"/>
  <a href="https://github.com/GetStream/stream-chat-android/releases"><img src="https://img.shields.io/github/v/release/GetStream/stream-chat-android" /></a>
</p>

<p align="center">
  <a href="https://deepwiki.com/GetStream/stream-chat-android"><img src="https://deepwiki.com/badge.svg" alt="Ask DeepWiki"></a>
</p>

<div align="center">

![stream-chat-android-client](https://img.shields.io/badge/stream--chat--android--client-6.47%20MB-lightgreen)
![stream-chat-android-ui-components](https://img.shields.io/badge/stream--chat--android--ui--components-11.83%20MB-lightgreen)
![stream-chat-android-compose](https://img.shields.io/badge/stream--chat--android--compose-13.77%20MB-lightgreen)
![stream-chat-android-ai-compose](https://img.shields.io/badge/stream--chat--android--ai--compose-2.28%20MB-lightgreen)
![stream-chat-android-ai-ondevice](https://img.shields.io/badge/stream--chat--android--ai--ondevice-1.66%20MB-lightgreen)
![stream-chat-android-ai-a2ui](https://img.shields.io/badge/stream--chat--android--ai--a2ui-.29%20MB-lightgreen)
![stream-chat-android-ai-openui](https://img.shields.io/badge/stream--chat--android--ai--openui-.83%20MB-lightgreen)

</div>

> **Note:** The SDK sizes reflect the maximum possible addition if none of their internal dependencies are already in your app. In most cases, the actual impact will be smaller.

This is the official Android SDK for [Stream Chat](https://getstream.io/chat/sdk/android/), a service for building chat and messaging applications. This library includes both a low-level chat SDK and a set of reusable UI components. Most users start with the UI components, and fall back to the lower level API when they want to customize things.

We're proud to say that we're the first Android Chat SDK that supports Jetpack Compose! We [released](https://github.com/GetStream/stream-chat-android/releases/tag/4.15.0) our Compose UI Components one day after the official Jetpack Compose 1.0 release and our team members have been working hard on it since then.

Now it's mature and stable enough for us to officially recommend it for all new applications and all modern chat implementations. If you're looking for something highly customizable and extremely performant, check out our [Compose SDK](https://getstream.io/chat/sdk/compose/).

The Android SDK supports both Kotlin and Java, but *we strongly recommend using Kotlin*.

> **Note**: The Compose SDK supports only Kotlin, since Compose uses Kotlin compiler plugins to process the UI.

### 🔗 Quick Links

* [Register](https://getstream.io/chat/trial/): Create an account and get an API key for Stream Chat
* [Chat Tutorial](https://getstream.io/tutorials/android-chat/#kotlin): Learn the basics of the SDK by building a simple messaging app (Kotlin or Java)
* [AI Agent Skills](https://getstream.io/agent-skills/docs/skills/stream-android/) for Claude Code, Cursor, and Codex
* [MCP Server](https://mcp.getstream.io/mcp)
* [UI Components sample app](/stream-chat-android-ui-components-sample): Full messaging app with threads, reactions, optimistic UI updates and offline storage
* [Compose UI Components sample app](/stream-chat-android-compose-sample): Messaging sample app built with Jetpack Compose!
* [Client Documentation](https://getstream.io/chat/docs/android/?language=kotlin)
* [UI Components Documentation](https://getstream.io/chat/docs/sdk/android/)
* [Compose UI Components Documentation](https://getstream.io/chat/docs/sdk/android/compose/overview/)
* [API docs](https://getstream.github.io/stream-chat-android/): Full generated docs from Dokka

## Current Version

**v7** is the current major version, for both the Compose and the XML UI components. Read the [v7 documentation](https://getstream.io/chat/docs/sdk/android/), find the latest release on the [releases page](https://github.com/GetStream/stream-chat-android/releases), and follow the [migration guide](https://getstream.io/chat/docs/sdk/android/migration-guides/migrating-from-v6-to-v7/) to upgrade from v6.

Newer features include:

- **Polls**: create polls, vote and show the results in the message list
- **Pinned messages**: pin messages and list a channel's pinned messages
- **Voice messages**: record, send and play back voice recordings
- **Threads**: reply in threads and browse them in a thread list
- **Drafts**: keep unsent messages and replies as drafts
- **Message reminders**: get reminded about a message, or save it for later
- **Scheduled messages**: schedule a message to be sent later
- **Location sharing**: share a static or a live location
- **Delivery and read receipts**: show when a message was delivered and read
- **Message translation**: translate messages automatically into each user's language
- **AI components**: streaming responses, reasoning and tool call steps, and generative UI with A2UI and OpenUI, in the [Stream Agents SDK for Android](https://github.com/GetStream/stream-agents-android)

## 👩‍💻 Free for Makers 👨‍💻

Stream is free for most side and hobby projects. To qualify, your project/company needs to have < 5 team members and < $10k in monthly revenue.
For complete pricing details, visit our [Chat Pricing Page](https://getstream.io/chat/pricing/).

## 🗺️ Overview and Documentation 📚

This SDK has one low-level artifact you can build on:

- [**Client**](/stream-chat-android-client): A low-level client for making API calls and receiving chat events, with built-in offline support (local caching and automatic retries).
    - [Documentation website](https://getstream.io/chat/docs/android/?language=kotlin)
    - [Offline Support](https://getstream.io/chat/docs/sdk/android/basics/offline-support/)

**We also have two UI SDKs**. You can use our Compose UI Components SDK, or if you're using older UI solutions, the XML-based UI Components:

- [**Compose UI Components**](/stream-chat-android-compose): Reusable and modular Composables for displaying conversations, lists of channels, and more!
  - [Sample app](/stream-chat-android-compose-sample)
  - [Documentation](https://getstream.io/chat/docs/sdk/android/compose/overview/)
  - [Compose SDK Guidelines](/stream-chat-android-compose/GUIDELINES.md)
- [**UI Components**](/stream-chat-android-ui-components): Reusable and customizable chat Views for displaying conversations, lists of channels, and more!
  - [Sample app](/stream-chat-android-ui-components-sample)
  - [Documentation](https://getstream.io/chat/docs/sdk/android/ui/overview/)

**For AI assistants** there are four separate artifacts. No other Chat SDK artifact depends on them:

- [**AI Compose Components**](/stream-chat-android-ai-compose): Composables for AI replies: streaming text, reasoning and tool-call steps, tool approvals and a composer.
  - [Sample app](/stream-chat-android-ai-compose-sample)
- [**On-device model**](/stream-chat-android-ai-ondevice): A model on the device, such as Gemini Nano, to answer when your agent can't.
- [**A2UI**](/stream-chat-android-ai-a2ui): Shows the generative UI agents write in [A2UI](https://a2ui.org) 1.0.
- [**OpenUI**](/stream-chat-android-ai-openui): Parses and runs OpenUI Lang, the language models answer in to describe generative UI, writes the system prompt that teaches it, and shows the answers with native Compose components: text, Markdown, layout (tabs, accordions, carousels), tables, forms, buttons, lists, follow-ups, card blocks and charts. `OpenUIRenderer` shows them in the generative UI of AI Compose Components.

Learn more about the modules by visiting [the documentation](https://getstream.io/chat/docs/sdk/android/).

## 📖 Tutorial

The best place to start is the [Compose Chat Messaging Tutorial](https://getstream.io/chat/compose/tutorial/). It teaches you the basics of using the Compose Chat SDK and also shows how to make frequently required changes.

>  **Note**: If you're using older UI toolkits, like XML, you can follow the [Android Chat Messaging Tutorial](https://getstream.io/tutorials/android-chat/) which features the XML-based UI Components.

## 🛠️ Installation and Getting Started 🚀

Releases are published to the [Stream Maven repository](https://browse.stream-io-repo.com/releases/stream-chat-android). Add it to your `settings.gradle.kts`, limited to Stream's artifacts:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://stream-io-repo.com") {
            content { includeGroup("io.getstream") }
        }
    }
}
```

Earlier versions remain available from Maven Central.

Releases are signed with the `Stream signing GPG key <support@getstream.io>`, available on [keyserver.ubuntu.com](https://keyserver.ubuntu.com) and [keys.openpgp.org](https://keys.openpgp.org). Its fingerprint is:

```
8D7A 3921 31F5 C43D C622  3BF9 CDED 0C9A 7CB9 25F7
```

Releases before 2026-11-13 are signed with the previous key, `23FAA776A6D5DC9E`, which was revoked on that date.

See the [Dependencies](https://getstream.io/chat/docs/sdk/android/basics/dependencies/) and [Getting Started](https://getstream.io/chat/docs/sdk/android/client/overview/) pages of the documentation.

## 🔮 Sample Apps

### Compose Sample App

Our Jetpack Compose implementation comes with its own [example app](/stream-chat-android-compose-sample), which you can play with to see how awesome Compose is.

To run the sample app, start by cloning this repo:

```shell
git clone git@github.com:GetStream/stream-chat-android.git
```

Next, open [Android Studio](https://developer.android.com/studio) and open the newly created project folder. You'll want to run the [`stream-chat-android-compose-sample`](/stream-chat-android-compose-sample) module.

Since Compose is a highly customizable SDK, we're eager to hear your feedback on how it helps you build complex Chat UI. [Open an issue](https://github.com/GetStream/stream-chat-android/issues) or reach us on X at [@getstream_io](https://x.com/getstream_io)!

### Sample App

However, if you're still using XML due to technical limitations, our UI Components SDK includes a fully functional [example app](/stream-chat-android-ui-components-sample) featuring threads, reactions, typing indicators, optimistic UI updates and offline storage. To run the sample app, start by cloning this repo:

```shell
git clone git@github.com:GetStream/stream-chat-android.git
```

Next, open [Android Studio](https://developer.android.com/studio) and open the newly created project folder. You'll want to run the [`stream-chat-android-ui-components-sample`](/stream-chat-android-ui-components-sample) app.

### Other Sample Apps

We also maintain a dedicated repository for fully-fledged sample applications at [GetStream/Android-Samples](https://github.com/GetStream/Android-Samples).

## 💡 Supported features 🎨

Here are some of the features that the SDK supports out-of-the-box:

- Channels list UI
- Channel UI
- Message reactions
- Link previews
- Image, video and file attachments
- Editing and deleting messages
- Typing indicators
- Read indicators
- Push notifications
- Image gallery
- GIF support
- Light and dark themes
- Style customization
- UI customization
- Threads
- Slash commands
- Markdown message formatting
- Unread message counts

For more, see the [SDK's website](https://getstream.io/chat/sdk/android/).

## 🛠️ R8 / ProGuard

When utilizing **R8**, the rules for shrinking and obfuscation are applied automatically.

If you are using **ProGuard**, you will need to add the following rules from [client](https://github.com/GetStream/stream-chat-android/blob/main/stream-chat-android-client/consumer-proguard-rules.pro) and [ui-common](https://github.com/GetStream/stream-chat-android/blob/main/stream-chat-android-ui-common/consumer-proguard-rules.pro) modules to your application.

You might also need apply rules for [Coroutines](https://github.com/Kotlin/kotlinx.coroutines/blob/master/kotlinx-coroutines-core/jvm/resources/META-INF/proguard/coroutines.pro), [Retrofit](https://github.com/square/retrofit/blob/master/retrofit/src/main/resources/META-INF/proguard/retrofit2.pro), [kotlin-reflect](https://github.com/JetBrains/kotlin/blob/master/core/reflection.jvm/resources/META-INF/proguard/kotlin-reflect.pro) and [OkHttp](https://github.com/square/okhttp) which are dependencies of the SDK.

## License

```
Copyright (c) 2014-2026 Stream.io Inc. All rights reserved.

Licensed under the Stream License;
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   https://github.com/GetStream/stream-chat-android/blob/main/LICENSE

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
