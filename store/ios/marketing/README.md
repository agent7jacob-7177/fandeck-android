# App Store marketing art

Look picked by the owner on 2026-12-22 (design B). DRAFT until the owner approves the files; nothing here is uploaded yet (task 2015).

- `header-5244x2950.png`: product page header (universal creative asset)
- `search-3840x2560.png`: search results image
- `iphone-*`, `ipad-*`: captioned screenshots, 1206 x 2622 and 2064 x 2752
- `duo-*`: captioned iPhone Duo screenshots, closed 1398 x 2034 and open 2853 x 2007 (`-open`); `generator/duo.py` makes them from the captures of `scripts/ios-duo-screenshots.sh`
- `social-*`: square, story and link images with the App Store badge
- `generator/`: HTML/Playwright scripts, shared by Fan Deck and Word of the World. They read the map, words, fonts and icons from both repos in ~/Code and raw app screens from the iOS CI artifacts (`appstore-*`).
