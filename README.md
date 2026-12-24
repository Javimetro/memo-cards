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

There is no build step. The fonts are Gabarito and Figtree, under the SIL Open Font License.
