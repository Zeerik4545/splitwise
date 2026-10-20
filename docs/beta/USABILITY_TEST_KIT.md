# Usability Test Kit (M10 beta gate)

For the facilitator. No programming knowledge needed except the one setup step in section 4, which a developer can do for you.

## 1. Goals

Find out whether ordinary people can do the five everyday money jobs the app promises, without help and without making costly mistakes.

| Target | Pass line |
|---|---|
| Unassisted completion, per task | at least 80% of participants |
| Critical-error rate (all attempts) | below 15% |
| Average confidence after each task | at least 4.0 out of 5 |

We are testing the app, not the person. Anything a participant struggles with is our problem.

## 2. Participants and screener

Recruit 5 to 8 people (aim for 8, expect 1 or 2 no-shows). Mix of ages and devices; at least 2 who have never used a bill-splitting app and at least 1 who uses a screen reader or large text.

Screener questions (ask by message or phone):

1. Do you have an Android phone you use every day? (must be yes)
2. In the last 3 months, have you shared a cost with friends, flatmates or family (a dinner, rent, a trip)? (must be yes)
3. How do you keep track of who owes what? (notes, memory, another app, spreadsheet). Record the answer; do not screen out.
4. Do you work in software, design, finance or accounting? (screen out: not representative)
5. Do you use large text, TalkBack, or dark mode on your phone? (record; we want some of each)
6. Are you available for 45 minutes, and are you happy to be screen-recorded? (must be yes)

Thank-you gift, if any, is paid whatever the result.

## 3. Consent script (read aloud, then ask for a yes)

> Thanks for helping. Today I'll ask you to do a few everyday money tasks in a new app. We're testing the app, not you; you can't do anything wrong, and if something is confusing that is useful for us to know.
>
> With your permission I'll record your phone screen and your voice so I can review the session later. The recording and my notes are only seen by the project team. Everything in the app is made-up practice data on a test account, not your own money or contacts. Please don't enter any real personal or financial information. We'll delete the recording after [30] days.
>
> You can stop at any time, skip any task or take a break, and it won't affect your thank-you gift. Please think aloud as you go. I may not answer questions during a task because I want to see what you'd do on your own.
>
> Are you happy to take part, and to be recorded? [yes / no]

Write down the yes, the date and the participant ID (P1, P2 ...). Never write names next to results.

## 4. Environment setup

Do this before each session (15 minutes). Ask a developer for the first two items.

- **Device.** A real mid-tier Android phone (not an emulator), charged, Do Not Disturb on, notifications off, brightness up, screen recording ready. Language English.
- **Build.** A **debug** build (the demo-data tool only exists in debug builds) pointed at the test Firebase project or the local emulators. Developer: `./gradlew :app:installDebug`. The debug build talks to the emulators at 10.0.2.2 by default; for a real device and a real test project set `connectEmulators = false` in `DefaultAppContainer` for the test build.
- **One fresh account per participant.** Create `usability+p1@<test domain>` ... `p8`. Verify the email. Sign in on the device. Never reuse an account after a session, because the participant's own entries change the starting state.
- **Load demo data.** With the app signed in, run (developer, or the facilitator from a laptop with the phone plugged in):

  ```
  adb shell am start -n com.example.splitwise/.debug.DemoDataActivity
  ```

  The phone also has a "Demo data" icon in the launcher that does the same. The screen shows a summary and ends with "Done, no errors." Running it again is safe (it never duplicates). If it says "Not signed in", sign in and open it again. Then press Home and open the Splitwise app to confirm the three groups appear.

  What it creates (for the account that is signed in; the other people are guests with no accounts):

  | Group | Currency | People | Used by |
  |---|---|---|---|
  | Flatmates | USD | you, Amina, Ben | Tasks 3 and 5 |
  | Book Club | USD | you, Dara, Eli, Farah | Tasks 1, 2 and 4 |
  | Beach Trip | EUR | you, Gus, Hana, Ivan | Extra realism: two payments and one reversed payment in Activity |

  In total: 15 expenses (equal, exact, percent and shares splits), 2 payments, 1 reversal. In Flatmates you owe Amina exactly $31.12 (three expenses) and Ben $30.00. In Book Club there is a "Pizza night" expense entered as $84.37.
- **Reset check.** Overview shows a balance owed in USD and EUR; Activity shows the payments. If the participant's account already has other data, use a new account.
- **Observer setup.** Screen recording running, timer ready, this document's score sheet open.

## 5. Warm-up (2 minutes)

"Open the app and look around for a minute. Say out loud what you think each part is for. You don't need to tap anything in particular." Don't correct anything. Then say: "I'll give you five situations. Please do each the way you naturally would."

## 6. The five tasks

Read the scenario aloud, and also hand it over on a card. Start the timer when they start; stop it when they say "done" or give up. Task order is fixed. Use the post-task question each time: **"How confident are you that you did that correctly? 1 = not at all, 5 = completely."**

Time limit per task: 4 minutes. Hint policy: first, say "What would you do if I weren't here?" That alone is not counted as assistance. Anything more specific (naming a screen or button) makes the task **assisted**. Stopping at the limit or giving up is **failed**.

### Task 1: Split a dinner equally

- **Starting state.** App open on Overview. The participant is "you".
- **Prompt.** "Last night you and three friends from your book club had dinner. You paid the whole bill, $83.47, and want it split evenly among the four of you. Record it so the app knows."
- **Success criteria.** A saved expense for $83.47 in Book Club, paid by the participant, split equally among all four people (shares $20.87, $20.87, $20.87, $20.86; the one-cent leftover is explained), visible in the group's list and on Overview. The participant can say what each person now owes.
- **Critical errors.** Saving in the wrong group or a different amount; leaving one of the four out; saving twice (a duplicate); believing it saved when it did not (for example while a warning or error was shown); choosing someone else as the payer.
- **Facilitator notes.** Note whether they find the add action unaided, whether they notice the review step and the one-cent note, how they pick the group and the people. Don't mention "Book Club" unless they ask which group (answer: "the one with your book club friends"). Note any time spent on the decimal keypad.
- **Confidence (1-5):** ____

### Task 2: One person didn't drink

- **Starting state.** Overview (or wherever they ended). Book Club has Dara, Eli, Farah.
- **Prompt.** "Same friends, a different evening. The bar bill was $120. Dara doesn't drink and only had a $15 meal; you, Eli and Farah split the rest of the $105 evenly among the three of you. You paid. Record that so Dara only pays for what Dara had."
- **Success criteria.** A saved $120 expense in Book Club, paid by the participant, with exact shares of $15.00 (Dara), $35.00 (participant), $35.00 (Eli), $35.00 (Farah), adding up to $120.00. Not an equal split.
- **Critical errors.** Shares that don't add up and saving anyway by overriding a warning; wrong payer; Dara charged the full equal share ($30); wrong group; a duplicate expense.
- **Facilitator notes.** Watch how they discover that an uneven split exists, how they cope with the "left to assign" hint, and whether they fall back to doing mental arithmetic on paper. Do not name the split types.
- **Confidence (1-5):** ____

### Task 3: Explain a balance

- **Starting state.** Overview. The participant owes Amina money from the Flatmates group.
- **Prompt.** "You've noticed the app says you owe Amina $31.12. Your flatmate asked 'why?'. Find out which purchases caused that amount and tell me what they were."
- **Success criteria.** The participant names the three expenses behind the amount (Groceries, Cleaning supplies, and Bus pass top-up) and understands that the bus pass reduced what they owe. They get there from the app's own explanation, not from guessing. Total they state: $31.12.
- **Critical errors.** Stating a wrong reason confidently (for example blaming the Internet bill, which relates to Ben); concluding they owe a different person or amount; giving up and saying "the app is wrong" without checking.
- **Facilitator notes.** Note the route they take (Overview, person, group, or expense detail) and any use of the "how this affects you" explanation. Do not hint at "tap Amina". Ask them to point to the line that proves it.
- **Confidence (1-5):** ____

### Task 4: Fix a typo

- **Starting state.** Book Club has a "Pizza night" expense that was entered as $84.37.
- **Prompt.** "A friend points out that the pizza night bill was really $83.47, not $84.37 as it was entered. Correct it, and then tell me whether anyone's share changed and by how much."
- **Success criteria.** The expense is saved with total $83.47 and a reason entered; the participant states that every share went down slightly (22 or 23 cents for each of the four people; the participant paid, so the others now owe them a little less), and ideally finds the change history showing 84.37 to 83.47.
- **Critical errors.** Creating a second expense instead of editing the existing one (the old stays and balances double); deleting the expense and losing history without realising; saving with the wrong amount; claiming nothing changed.
- **Facilitator notes.** Note whether they find edit unaided, whether the before/after preview and the reason field make sense, and how they find the impact. Do not say "edit". If a conflict message appears, record it as a finding.
- **Confidence (1-5):** ____

### Task 5: Record a payment made outside the app

- **Starting state.** Flatmates: the participant owes Ben $30.00.
- **Prompt.** "Yesterday you handed your flatmate Ben $25 in cash toward what you owe him. Record that in the app and tell me how much you still owe him."
- **Success criteria.** A payment of $25.00 from the participant to Ben, saved in Flatmates, and the participant states the remaining amount, $5.00, from the app's own screen. Nothing implies the app moved any money.
- **Critical errors.** Recording it the wrong direction (Ben paying the participant); recording it as an expense rather than a payment; wrong person or amount; saving a payment of the full $30 or more; saving twice; not noticing a failed save.
- **Facilitator notes.** Note whether the "this doesn't move money" wording is understood, whether the amount defaults help or confuse, and how they check what remains. If they try to pay more than $30, note the block message and how they react.
- **Confidence (1-5):** ____

## 7. Debrief (10 minutes)

Ask, and let silence work:

1. In your own words, what is this app for?
2. What was the easiest thing? The hardest? What made you hesitate?
3. Was there a moment you didn't trust what the app was telling you? Which screen?
4. When the app said something was saved, waiting or failed, did you always know which? (Probe: offline, pending.)
5. Did anything surprise you (a word you didn't expect, a button you didn't find)?
6. How would you do these tasks today without this app?
7. Would you use this with real friends and real money? What would stop you?
8. Is anything about what the app stores or shows about you concerning?
9. Anything you wish it could do that it didn't?

Finish: thank them, confirm the gift, remind them of the deletion date.

## 8. Score sheet (one copy per participant)

Participant ID: ____  Date: ____  Device / font size / theme / TalkBack: ____  Account: ____

Result codes: **U** = completed unassisted, **A** = completed with assistance, **F** = failed or gave up.

| Task | Result (U/A/F) | Time (mm:ss) | Errors (count; mark critical with C) | Confidence 1-5 | Notable quotes / observations |
|---|---|---|---|---|---|
| 1 Equal split, $83.47 | | | | | |
| 2 Exact split, $120 | | | | | |
| 3 Explain the $31.12 | | | | | |
| 4 Correct 84.37 to 83.47 | | | | | |
| 5 Record $25 payment | | | | | |

Session notes (technical issues, moderator slips such as leading hints): ____

### Master table (one row per participant)

| Participant | T1 | T2 | T3 | T4 | T5 | Critical errors | Avg confidence |
|---|---|---|---|---|---|---|---|
| P1 | | | | | | | |
| P2 | | | | | | | |
| ... | | | | | | | |
| **Unassisted rate** | _/n | _/n | _/n | _/n | _/n | | |

## 9. Computing the targets

- **Unassisted completion (task t)** = number of U for task t divided by number of participants who attempted it. Pass at 80% or more. With 5 people this means 4 of 5; with 8, 7 of 8 (6 of 8 is 75%: fail).
- **Critical-error rate** = number of attempts (participants x tasks) containing at least one critical error divided by total attempts. Pass below 15%. With 5 participants (25 attempts) this means at most 3 attempts.
- **Average confidence** = mean of all confidence ratings for the task (report per task; the gate needs every task at 4.0 or more).
- Assisted and failed attempts both count as "not unassisted". Time is reported as a median per task; it is not a pass criterion.
- If a task fails a target, write up the cause as findings (section 10), fix, and re-run that task with at least 3 new participants.

## 10. Severity scale and findings log

| Severity | Meaning | Gate rule |
|---|---|---|
| 4 Blocker | Participant cannot complete the task, or loses/corrupts money data, or a critical error is likely | Must be fixed before beta |
| 3 Major | Completed only with assistance or after a long detour; many hit it | Fix before beta unless lead signs off to defer |
| 2 Minor | Noticed, slowed down, recovered alone | Backlog |
| 1 Cosmetic | Wording, polish, no effect on success | Backlog |

Findings log (one row per distinct problem, merged across participants):

| ID | Task | Screen | What happened | Participants (n of N) | Severity 1-4 | Evidence (recording time) | Proposed fix | Owner | Status |
|---|---|---|---|---|---|---|---|---|---|
| F1 | | | | | | | | | |

After the last session: fill the master table, compute section 9, link the log and results from `docs/beta/BETA_GATE_CHECKLIST.md`.
