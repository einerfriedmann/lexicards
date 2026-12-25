# LexiCards Android · stable updates from 0.10.0

Publish only the signed stable variant to the existing download page. The debug and legacy release variants have different identities. Leave previous installations in place. The first stable install is separate.

- Keep package com.lexicards.app.next.stable and increase versionCode for each published build. Keep the WebView HTTPS origin, IndexedDB store and keys. Read the stored database before writing. Implement and test a migration before any schema change.
- Run npm test and ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleStable. Check both jobs. Use outputs/apk/stable/app-stable-unsigned.apk from the exact tested commit.
- Sign offline with Java 17+ and Google's com.android.tools.build:apksig:8.7.3. Verify jar SHA-256 c070ed1394629d74641aa0906f60b2ffa1ee77e6366a1f93437f59717b1aeb89 first. Keep the owner's private PKCS12 outside source, build artifacts and hosting. Never regenerate it for updates.
- Run `java -cp /path/to/apksig-8.7.3.jar tools/SignStable.java /private/path/owner.p12 /path/to/app-stable-unsigned.apk /outside/repo/LexiCards.apk`. This checks the pinned certificate and verifies the signed APK. Confirm package ID and version before publishing.
- Test the update over a prior stable installation with nested decks, examples, scheduling and history. Do not uninstall or clear app storage. Never use a fresh install to claim upgrade compatibility.

Autofill is optional. Only after opt-in, shared words use MyMemory and Free Dictionary API and examples use MyMemory. Up to 40 recent successful word lookups are cached locally. Turning the option off clears the cache. Review draft fields before saving.
