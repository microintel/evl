<div align="center">

<img src="icon-192.png" alt="EVL logo" width="96" height="96">

# EVL · English Vocabulary Learning

**Learn about 3,600 English words, a few minutes a day.**
Free, works offline, and nothing to sign up for.

*Developed by Microintel*

</div>

---

## What is EVL?

EVL is a simple app that helps you build your English vocabulary. The words are split into **180 small lists of 20 words**, so you always know what to study next and never feel overwhelmed.

It remembers what you know and what you find tricky, and brings words back at the right time so they actually stick.

## What you can do

- **Study list by list** – Pick a list and learn its 20 words at your own pace.
- **See what each word means** – Tap any word to read its definitions and example sentences.
- **Hear how it sounds** – Tap the speaker icon to hear a recorded pronunciation (or your device's voice when offline). The IPA spelling is shown too.
- **Word family** – Tap the family icon to see verb tenses, synonyms, opposites and related words.
- **Practice in different ways**
  - **Flashcards** – flip through words and check yourself
  - **Quiz** – choose the right meaning
  - **Spelling** – type the word you hear or see
  - **Mixed** – a bit of everything
- **Review at the right time** – Words you know well come back less often; words you miss come back sooner. Open **Review** to see what's due today.
- **Tools** – The Tools tab holds **Review** and **Worksheet**.
- **Printable worksheet** – In Tools → Worksheet, pick a day range, a word count, or all days, then download a PDF with each day's words (numbered) and 30 tick boxes per word, like an attendance sheet.
- **Set a daily goal** – Choose 10, 20, 30, 50 or 100 words a day and watch your progress ring fill up.
- **Build a streak** – Study every day to keep your streak going.
- **Track your progress** – See how many words you have mastered, your accuracy, a 14-day activity chart, and the words you find trickiest.
- **Earn rewards** – Every correct answer gives **+10 XP** (levels Beginner → Master), with sounds, vibration, a green pulse or a shake, a combo counter, and occasional *Lucky word: 2x XP*. Finish a list for 1–3 stars and confetti, unlock badges, fill the daily ring for a celebration, and open the daily mystery chest after your first session.
- **Keep your streak safe** – A streak freeze automatically covers one missed day. You start with one and earn another every 7 days.
- **60-second challenge** – In Tools (or on Home): answer as many meanings as you can in a minute and beat your high score.
- **Reels counter** – Reels shows how many words you have learned today, live.
- **Pick your look** – Switch between a White and a Black theme.

## Use it on your phone

EVL is made to feel like a real mobile app.

1. Open the EVL website in your phone's browser.
2. **iPhone:** tap *Share* → *Add to Home Screen*.
   **Android:** tap the menu (⋮) → *Install app* or *Add to Home screen*.
3. Open it from your home screen like any other app.

On a computer, EVL shows a sidebar for easy navigation. On a phone, it shows tabs at the bottom.

## Works offline

After you have opened EVL once, it keeps working without internet. Word lists, meanings, examples, pronunciation guides, word families and your progress are all stored on your device. Recorded pronunciation audio you have already played is remembered too.

## Your progress is private

- Everything is saved **on your own device**. There are no accounts and no sign-up.
- Your progress is not sent to any server.
- Word data comes from real dictionaries (see **Where the word data comes from**). The only online request is to the free [dictionaryapi.dev](https://dictionaryapi.dev) service, for recorded pronunciation and a few extra examples, and it sends just the word.

> **Good to know:** Because progress lives on your device, clearing your browser data will erase it. Use the backup feature below to keep it safe.

## Back up your progress

Go to **Progress → Backup**:

| Button | What it does |
| --- | --- |
| **Export** | Saves your progress as a file you can keep |
| **Import** | Restores progress from a saved file (handy on a new phone) |
| **Reset all** | Erases all progress and starts fresh |

## Tips for learning faster

- Study a little **every day** instead of a lot once in a while.
- Do your **Review** first, then move on to a new list.
- Say the word out loud after you hear it.
- Try the **Spelling** mode for words you keep forgetting.

## Common questions

**Is it free?**
Yes.

**Do I need to create an account?**
No. Just open it and start learning.

**A word says "Offline". What do I do?**
A few small words (like *among* or *nor*) aren't in the built-in dictionary and are fetched online the first time. Connect to the internet and tap **Retry**.

**I can't hear any sound.**
Check that **Audio** is turned on in **Progress → Settings**, and that your device volume is up.

**My progress disappeared.**
This can happen if browser data was cleared. Restore it with **Import** if you made a backup.

## Where the word data comes from

Everything is real dictionary data, nothing is AI-written or guessed. It is built once with `tools/build_lexicon.py` and saved in `lexicon.json`:

| What | Source |
| --- | --- |
| Meanings, example sentences, synonyms, opposites, word family | [Princeton WordNet 3.0](https://wordnet.princeton.edu) |
| Pronunciation (IPA) and syllables | [CMU Pronouncing Dictionary](https://github.com/cmusphinx/cmudict) |
| Verb tenses, irregular plurals, -er / -est forms | [lemminflect](https://github.com/bjascob/LemmInflect) |
| Recorded audio, extra examples, words WordNet lacks | [dictionaryapi.dev](https://dictionaryapi.dev) (live) |

To rebuild: `pip install wn==0.0.23 cmudict lemminflect` then `python3 tools/build_lexicon.py`.

---

<div align="center">

**EVL · English Vocabulary Learning**
Developed by **Microintel**

</div>
