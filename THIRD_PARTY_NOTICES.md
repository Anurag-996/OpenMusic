# Third-Party Notices and Licensing

OpenMusic incorporates and links to the third-party libraries listed below, and interacts with external catalog and lyrics services. All product names, logos, and brands are property of their respective owners.

---

## 1. Bundled & Linked Libraries

| Component | Version | License | Purpose |
| :--- | :--- | :--- | :--- |
| **Zemer Cipher** (`com.github.ZemerTeam:zemer-cipher`) | `55ef918b75` | **GPL-3.0** | Stream signature deobfuscation, parameter transformation, and player config resolution |
| **AndroidX Media3** (`exoplayer`, `session`, `ui`, `datasource-okhttp`) | `1.5.1` | Apache-2.0 | Audio playback, buffering, background service, media notifications, and Android Auto |
| **Jetpack Compose BOM & UI** (`ui`, `graphics`, `material3`, `material-icons-extended`) | `2026.02.01` | Apache-2.0 | Declarative UI toolkit, animations, and Material 3 components |
| **AndroidX Core KTX** (`core-ktx`) | `1.19.0` | Apache-2.0 | Kotlin extensions for Android framework APIs |
| **AndroidX Lifecycle** (`runtime-ktx`, `viewmodel-compose`) | `2.11.0` | Apache-2.0 | Lifecycle-aware state and ViewModel integration |
| **AndroidX Activity Compose** (`activity-compose`) | `1.13.0` | Apache-2.0 | Activity host and edge-to-edge Compose integration |
| **AndroidX Navigation Compose** (`navigation-compose`) | `2.8.8` | Apache-2.0 | Screen navigation graph and transitions |
| **OkHttp** (`okhttp`, `logging-interceptor`) | `4.12.0` | Apache-2.0 | HTTP networking for catalog, lyrics, and streaming (`logging-interceptor` is debug-only) |
| **Kotlin Standard Library & Compiler** | `2.2.10` | Apache-2.0 | Programming language and runtime |
| **Kotlinx Coroutines** (`core`, `android`) | `1.9.0` | Apache-2.0 | Asynchronous concurrency and Flow streams |
| **Kotlinx Serialization JSON** | `1.7.3` | Apache-2.0 | JSON parsing and local data serialization |
| **Coil** (`coil-compose`) | `2.7.0` | Apache-2.0 | Asynchronous image loading and disk caching |
| **Haze** (`dev.chrisbanes.haze`) | `1.6.10` | Apache-2.0 | Translucent backdrop blur effects for floating surfaces |
| **Timber** (`com.jakewharton.timber`) | `5.0.1` | Apache-2.0 | Structured logging (planted in debug builds only) |

### Test-Only Dependencies *(not packaged into release binaries)*

| Component | Version | License |
| :--- | :--- | :--- |
| **JUnit 4** (`junit:junit`) | `4.13.2` | EPL-1.0 |
| **AndroidX Test JUnit** (`androidx.test.ext:junit`) | `1.3.0` | Apache-2.0 |
| **Espresso Core** (`androidx.test.espresso:espresso-core`) | `3.7.0` | Apache-2.0 |

---

## 2. Detailed License Notices

### Zemer Cipher (GPL-3.0)
- **Source:** https://github.com/ZemerTeam/zemer-cipher
- **License:** GNU General Public License v3.0 — https://www.gnu.org/licenses/gpl-3.0.html
- **Notice:** OpenMusic integrates `zemer-cipher` for stream signature deobfuscation and related player configuration handling. Because this component is licensed under GPL-3.0, redistribution of OpenMusic binaries that incorporate it is subject to the terms and conditions of the GNU General Public License version 3.0, including corresponding source-availability obligations where applicable.
- **Warranty Disclaimer:** This component is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GPL-3.0 license text for details.

### Apache License 2.0 Components
All components marked **Apache-2.0** above (AndroidX, Jetpack Compose, Media3, OkHttp, Kotlin / Kotlinx, Coil, Haze, and Timber) are licensed under the Apache License, Version 2.0:
- **License text:** https://www.apache.org/licenses/LICENSE-2.0
- Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.

### Eclipse Public License 1.0 (Test-Only)
- **JUnit 4** is used solely for automated unit testing and is not included in shipped APKs.
- **License text:** https://www.eclipse.org/legal/epl-v10.html

---

## 3. External Services & Content Sources

These services are **not bundled** inside OpenMusic; the app connects to them over HTTPS at runtime. Availability, accuracy, and terms of use are governed by each provider:

- **YouTube Music (InnerTube):** Music catalog metadata, search results, artwork, audio streams, and timed lyrics retrieved via InnerTube endpoints.
- **LRCLIB:** Community-maintained open-source database for synced and plain lyrics — https://lrclib.net
- **SimpMusic Lyrics:** Public third-party synced lyrics endpoint matched by track identifier.
- **KuGou Lyrics:** Public third-party LRC lyrics endpoint.

---

## 4. Non-Affiliation & Trademark Disclaimer

OpenMusic is an independent, unofficial project and is **not affiliated with, endorsed by, sponsored by, or connected to** Google LLC, YouTube, YouTube Music, or any of the external lyrics providers listed above.

All trademarks, service marks, artist names, album artwork, lyrics, and audio content remain the property of their respective copyright holders.
