const assert = require('node:assert/strict');
const fs = require('node:fs');
const gradle = fs.readFileSync('app/build.gradle.kts','utf8');
const main = fs.readFileSync('app/src/main/java/com/lexicards/app/MainActivity.kt','utf8');
const app = fs.readFileSync('app/src/main/assets/app.js','utf8');
// These values select the installed package, WebView origin and IndexedDB store.
assert.match(gradle,/applicationId\s*=\s*"com\.lexicards\.app\.next"/);
assert.match(gradle,/buildTypes.create\("stable"\)\s*\{\s*applicationIdSuffix\s*=\s*"\.stable"/);
assert.match(main,/APP_HOST = "appassets\.androidplatform\.net"/);
assert.match(main,/HOME = "https:\/\/\$APP_HOST\/assets\/index.html"/);
assert.ok(app.includes("indexedDB.open('LexiCardsStorage', 1)"));
assert.ok(app.includes("const DB_KEY = 'lexicards-sqlite-binary'"));
assert.ok(app.includes("transaction('db', 'readonly')"));
