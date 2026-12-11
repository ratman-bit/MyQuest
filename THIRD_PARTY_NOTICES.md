# Third-party notices

MyQuest itself is released under the Apache License 2.0, see [LICENSE](LICENSE)
and [NOTICE](NOTICE). The app is built with, and its APK contains, the
third-party software listed below. Each component stays under its own license.
Full license texts are in the [licenses](licenses) folder.

## Libraries shipped in the app

| Component | Used for | License |
| --- | --- | --- |
| [libadb-android](https://github.com/MuntashirAkon/libadb-android), Copyright 2021 Muntashir Al-Islam | Wireless ADB pairing and connection (Force USB ADB) | GPL-3.0-or-later or Apache-2.0, used here under Apache-2.0 |
| [spake2-java](https://github.com/MuntashirAkon/spake2-java), Copyright 2021 Muntashir Al-Islam | Pairing-code key exchange used by libadb-android | LGPL-3.0 |
| [Conscrypt](https://github.com/google/conscrypt) | TLS 1.3 for wireless ADB | Apache-2.0 |
| [Bouncy Castle](https://www.bouncycastle.org/), Copyright (c) 2000 - 2023 The Legion of the Bouncy Castle Inc. | Creating the app's ADB certificate | MIT |
| [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/androidx), including Material 3, Material Icons, Room, DataStore, Lifecycle and Activity | User interface and storage | Apache-2.0 |
| [Kotlin standard library](https://kotlinlang.org/) and [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Language runtime | Apache-2.0 |
| [Okio](https://github.com/square/okio) | Used by DataStore | Apache-2.0 |
| [JetBrains annotations](https://github.com/JetBrains/java-annotations) and Guava ListenableFuture | Used by the libraries above | Apache-2.0 |

### spake2-java and the LGPL

spake2-java is used unmodified, as a separate library, under the GNU Lesser
General Public License version 3. You may replace it with your own build of
that library: MyQuest's complete source code and build scripts are in this
repository, so the app can be rebuilt against a modified copy. The LGPL-3.0
text is in [licenses/LGPL-3.0.txt](licenses/LGPL-3.0.txt) and the GPL-3.0 text
it refers to is in [licenses/GPL-3.0.txt](licenses/GPL-3.0.txt).

### Bouncy Castle license

Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies
of the Software, and to permit persons to whom the Software is furnished to do
so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Code adapted into the app

The NaCl implementation in `app/src/main/java/com/myquest/protocol/crypto/NaCl.kt`
is a Kotlin port of [TweetNaCl](https://tweetnacl.cr.yp.to/) by Daniel J.
Bernstein, Bernard van Gastel, Wesley Janssen, Tanja Lange, Peter Schwabe and
Sjaak Smetsers, which its authors placed in the public domain.

## Artwork

- The MyQuest logo, icon and banner in [branding](branding) are original work
  and are covered by MyQuest's license. The banner lettering was drawn from
  the [Fredoka](https://fonts.google.com/specimen/Fredoka) typeface, which is
  licensed under the SIL Open Font License 1.1.
- The headset pictures in `app/src/main/res/drawable-nodpi` are product images
  published by Meta Platforms, Inc. They are used only to show which headset
  model is connected, remain the property of Meta, and are not covered by
  MyQuest's license.

## Trademarks

Meta, Meta Quest, Quest, Oculus and Meta Horizon are trademarks of Meta
Platforms, Inc. MyQuest is an independent project. It is not affiliated with,
endorsed by or sponsored by Meta.
