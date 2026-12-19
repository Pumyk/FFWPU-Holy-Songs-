# Publish books and song corrections

This workflow is enabled once by adding it to the publishing repository.
No manual JSON work or reader imports are needed afterwards.

**Fix a song:** Open [the song list](SONGS.md) on GitHub, tap the song,
choose **Edit**, and correct the plain text. Use a blank line between verses
and a line beginning with **Chorus:** for a chorus. Keep the filename unchanged.
Save the change to main or merge your pull request.

**Add a book:** Upload a PDF of 20 MiB or less to [content/books](books/).
Name it with hyphens, e.g. `Study-Guide.pdf`; readers see “Study Guide”.
Only upload material you have permission to distribute.

The **Publish library books and song corrections** GitHub Action validates the
files and creates the next manifest revision. Existing records are preserved.
Replacing the PDF at the same filename gives the changed PDF its own cache key.
Invalid uploads do not replace the previous manifest. If a protected main
branch blocks the Actions bot, use a reviewed manifest commit via a pull
request; don't disable branch protection.

Readers see new song text after the next refresh. Supported Android builds
download new PDFs silently on an unmetered network, usually Wi-Fi. A book
remains available to open on demand if it hasn't downloaded yet. Android
controls the background schedule and may defer downloads. New code and UI
are still delivered as an APK.

## Advanced: manual manifest editing

Use this for new songs or optional metadata the publisher does not manage. Preserve the existing manifest revision number format and increment `revision` on a manual change (use 2 if missing). For books, the publisher validates PDFs under `content/books/`; add the file first.

Songs and books listed in `manifest.json` are fetched by the app on launch
(cached for offline). **Users get new content without updating the app.**

### How to add a song

1. Open `manifest.json`.
2. Add an entry to `songs`:

```json
{
  "id": "my-new-song",
  "title": "My New Song",
  "number": "",
  "artist": "Author / source",
  "album": "Holy Songs",
  "category": "holy-songs",
  "lyrics": "First line here.\nSecond line.\n\nSecond verse here."
}
```

3. Use `\n` for line breaks and a blank line (`\n\n`) between verses.
4. Commit to `main`. Everyone's app picks it up on next launch.

`id` must be unique (letters, numbers, hyphens). If an `id` matches a bundled
song, the remote version replaces it (useful for lyric corrections).

### How to add a book (PDF)

1. Upload the PDF into `content/books/`.
2. Add an entry to `books`:

```json
{
  "id": "my-book",
  "title": "My Book Title",
  "author": "Author Name",
  "url": "content/books/my-book.pdf",
  "pages": 123,
  "note": "Optional short description"
}
```

3. Commit to `main`. The book appears on the Books shelf; after a user opens
   it once, it is cached and works offline.

Keep PDFs under ~20 MB. The app always keeps its bundled content as the
offline base, so a bad manifest can never break the app.
