# Memo Cards

Flashcards for learning English words from Spanish, with spaced repetition. It runs at https://javimetro.github.io/memo-cards/

- See the Spanish side, remember the English, then slide a bar from hard to easy. The bar sets when the card comes back.
- Tap Listen to hear the word in the phone's own voice.
- Sort cards into decks, search them, and save a copy for Anki.

## Where the cards are

This repository holds only the app. The cards are in one file, `cards.json`, in a private repository. The page reads and writes it through GitHub's API with a fine-grained key that opens only that repository. The key is saved in the browser and is never in this code.

To use it with your own cards, change `REPO` in `app.js` and add a `cards.json` with `{"decks": {}, "cards": {}}` to your private repository.

## Files

| File | What it does |
|---|---|
| `index.html` | The page and its styles |
| `app.js` | Reviews, decks, speech and saving to GitHub |
| `sw.js` | Lets the app open offline |
| `android/` | The Android app and its Home screen widget |

The page has no build step. The fonts are Gabarito and Figtree, under the SIL Open Font License.

## The Android app

The app shows this same page from its own files, and adds a widget. Both use one store on the phone (`Store.java`), which syncs with GitHub, so cards and progress are the same everywhere. The key is encrypted with Android's secure storage. In the app, `app.js` talks to that store through `window.MemoApp`.

The rule for when a card comes back is in `plan()` in `app.js` and in `Rules.java`. Change both together, then refresh the test values:

```bash
cd android
node rules-check.js > app/src/test/resources/plan.json
gradle testDebugUnitTest
gradle assembleRelease   # needs MEMO_KEYSTORE (a file) and MEMO_KEYSTORE_PASSWORD
```

Raise `versionCode` for each new version, and sign it with the same keystore, or Android will not install it over the old one. The keystore is not in this repository and must never be.
