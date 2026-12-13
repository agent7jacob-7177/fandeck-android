# IARC content rating questionnaire (task 912)

Answers are based on what the app shows: athlete names, photos from Wikimedia Commons, text facts (teams, years, stats, awards), no Wikipedia prose in the UI as far as the code shows, no user content, no ads, no purchases. Play Console wording varies by questionnaire version; UNVERIFIED: re-check the exact questions in the Console.

| Question | Answer | Reason |
|---|---|---|
| App category | **Reference, News, or Educational** (fallback: "All other app types") | The app is a lookup of facts about athletes; not a game, social, or messaging app |
| Violence (cartoon, fantasy, realistic, blood, sexual violence) | No | No depictions of violence; photos are of athletes, mostly portraits |
| Sexuality / nudity | No | No such content in the app or its data schema; photos are Commons portraits (see caveat) |
| Profanity / crude humour / language | No | Text is names, teams, numbers and short data fields |
| Controlled substances (drugs, alcohol, tobacco) | No | None shown or referenced |
| Gambling (real or simulated) | No | No betting, odds, or casino mechanics |
| Fear / horror | No | None |
| User interaction / UGC (users can interact or exchange content) | **No** | No accounts, chat, sharing, comments or uploaded content. The share button is hidden (`SHARE_ENABLED = false`) |
| Shares user's location with others | No | No location permission or code |
| Digital purchases | No | No billing library, no paid features |
| Unrestricted internet access / web browsing | **No** | No WebView or in-app browser. The only links (photo file page, licence text) open the user's own browser when tapped (`BigCard.kt:333,353`) |
| Personal information shared publicly | No | No profiles or posting |
| Ads | No | None |

**Expected rating:** IARC Everyone / ESRB Everyone / PEGI 3 / USK 0 / (Australia G, Brazil L). Final ratings come from the questionnaire, not from this table.

**Caveat on third-party content:** live search returns any athlete Wikidata lists for a sport, with the Commons photo chosen by Wikidata (property P18). The app only keeps photos with a public-domain, CC0, CC BY or CC BY-SA licence and has no moderation step of its own. Combat-sport or swimwear photos are possible in principle. This does not change the expected answers, but it is the reason answers are "No" to sexuality only on the basis of no content found, not a guarantee. If a reviewer disputes it, the fallback is to disable live photos.
