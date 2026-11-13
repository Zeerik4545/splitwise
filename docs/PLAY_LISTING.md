# Play Store listing: Bill Buddy

Paste into Play Console → Grow users → Store presence → Main store listing. Limits: name 30, short 80, full 4000 chars.

**App name:** Bill Buddy

**Short description** (75 chars):
Split bills with friends, flatmates and trips. See who owes whom, and why.

**Full description:**

Bill Buddy keeps shared money simple and honest. Record an expense in seconds, split it the way you agreed, and always see exactly who owes whom.

SPLIT ANY WAY
• Equally, by exact amounts, by percentage or by shares
• Leftover paisa or cents are shown before you save, never hidden
• Add guests who don't have the app

GROUPS AND FRIENDS
• Flatmates, trips, dinners, book clubs, or one-to-one with a friend
• Invite people with a link over WhatsApp, text or email
• Find friends from your contacts (contacts are never uploaded)

EVERY NUMBER EXPLAINED
• Tap any balance to see the expenses and payments behind it
• Edits are kept in a history, and deleted expenses can be restored
• Activity timeline with filters and search

MANY CURRENCIES
• PKR, INR, AED, SAR, USD, EUR, GBP and more
• Amounts in different currencies are never silently converted or added together

SETTLE UP YOUR WAY
• Record cash or bank-transfer payments when you pay someone back
• Bill Buddy never holds or moves your money

WORKS OFFLINE
• Add expenses with no signal; they sync when you're back online
• Pending and failed changes are clearly marked

Sign in with email or Google. Light and dark themes, right-to-left layouts and large text are fully supported.

**Category:** Finance · **Tags:** bill splitting, expense sharing, group expenses

**Graphics** (`design-assets/brand/`): app icon `play_icon_512.png`. Still needed: feature graphic 1024×500, 2–8 phone
screenshots (`tools/screenshots.sh` produces them).

## Data safety form (answers from the code; check before submitting)

| Data | Collected | Why | Shared |
|---|---|---|---|
| Name, email address | Yes, required | Account, finding friends | Visible to other signed-in users (profile) |
| Phone number | Optional | Friends can find you | No |
| Contacts | Read on device only, not collected | Pick people to invite | No |
| Financial info (expenses, payments you enter) | Yes | App functionality | Only with members of the same group/expense |
| Device IDs (FCM token) | Yes | Push notifications | No |

Encrypted in transit: yes (Firebase). Users can request deletion: yes, in the app and at
`https://splitwise-9d8c08.web.app/delete-account/`. Privacy policy: `https://splitwise-9d8c08.web.app/privacy/`.
Contact email: ask2zeerik@gmail.com.
