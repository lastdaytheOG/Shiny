# Shiny release notes

The same notes appear in the app under *Settings → About → What's New*. APKs are on the [Releases](https://github.com/lastdaytheOG/Shiny/releases) page.

## 1.4.2

Updates now download straight from the website, so an old version can't come back.

**New**
- Shiny can show you an important message from the developer, once, when you open the app.

**Improved**
- Update opens the download on shinymusic.in. Shiny no longer needs permission to install apps.
- If Shiny can't check for updates, you can still download the newest version from the website.

**Fixed**
- Updating from About no longer installs the old version again and again.
- The old update file is removed, which frees about 60 MB.

## 1.4.1

A better lock screen, every top song in Listening Stats, and fixes for eight crashes.

**New**
- Hide the clock on any lock screen layout, each on its own.
- Top Songs in Listening Stats has a Show all button, so you can see every song and not only the first 10.

**Improved**
- The Full Screen lock screen is redesigned: the cover fills the page, with the title and lyrics in the space below.
- Lock screen controls have more room, and Next shows the song's cover.
- The lock screen player tries again when the phone doesn't open it the first time, and keeps the layout you chose.

**Fixed**
- Shiny opens again on Android 8 and 9.
- Home no longer crashes when the same genre row appears twice.
- The Ring player style no longer crashes on Android 8 to 11.
- The Ring Poster style and its preview no longer crash on Android 12 and older.
- Pressing play on a headset or in the notification no longer crashes Shiny when nothing can start.
- Opening an album from a song's menu no longer crashes after you rotate the phone.
- Fixed a crash when a pop-up opened just after its screen had closed.
- Long downloads no longer crash Shiny on Android 15 and newer. Unfinished downloads continue when you open the app.

## 1.4.0

A lock screen player, imports from other music apps, your Recap, and a lighter, smoother app.

**New**
- Lock screen player: five layouts with a glass clock, and an editor to make it yours.
- Bring your music with you: import playlists and listening history from links, files and other apps.
- Themes: whole looks with their own colours and corners. Save your own.
- Audio: every sound setting in one place, with lossless playback and ReplayGain.
- Recap tells the story of your listening, from your profile page.
- Lossless playback from the files on your phone or your own music server.
- Smart playlists, folders, a tag editor, a duplicate finder and playlist backup.
- Lyrics effects, text sizes, fonts and colours, and a lyrics widget.
- Make a ringtone from any part of a song and hear it before you save it.

**Improved**
- Shiny uses less memory and battery when it's in the background, and does less work while a menu is open.
- The Turntable and Dial players are rebuilt, and every song can use Poster or Full screen artwork.
- Listen Together keeps time better, with a clearer queue and new pages.
- Radio and Autoplay stop repeating songs you just heard, and follow your taste.
- Smart Blend moves between songs in time with the music.
- Import and audio source pages are simpler, with less text.

**Fixed**
- Update notifications arrive more reliably, and a dot shows in Settings and About when a new version is ready.
- Search and radio keep working when YouTube refuses an old sign-in.
- The lock screen player no longer asks for a setting your phone doesn't have, and closes after a fingerprint unlock.
- More songs are found in high quality, without mixing in live or remix versions.
- Music no longer stutters when you switch apps, and lyrics fit when the phone is sideways.

## 1.3.3

A more personal Home, a new Audio studio, and a smoother way to find and play music.

**New**
- Your listening profile brings together your last 12 songs and your top 10 by listening time.
- The Audio hub includes parametric and 10-band EQ, audio effects and crossfade controls.
- Set a song as your ringtone by choosing a 15-second excerpt.
- Browse compatible song lists in the interactive Spiral style.
- Choose the Minimal Home style, hide or reorder Home sections, and preview player styles before selecting one.

**Improved**
- Home, Discover, Library, Search, Now Playing, Settings and Customisation have clearer layouts and more considered motion.
- Search and first launch make useful actions easier to find. Discover puts trending music up front.
- The mini-player supports a horizontal flick to skip and an upward swipe to open Now Playing.
- Playback can start from a verified stream while song details load, and partially downloaded tracks can preload.
- Unneeded off-screen animation, repeated drawing and background work are reduced to keep the interface responsive.
- YouTube Music sync shows status and progress, supports manual refresh, and retries failed or incomplete results safely.

**Fixed**
- Choose a version filters unrelated artists with the same song title and no longer stays stuck loading.
- Incomplete YouTube Music results no longer reconcile into the saved library.
- Listening stats avoid counting repeated plays as separate entries for the same song on the same day.
- Ringtone conversion reports progress and completes without leaving its loading dialog running indefinitely.
- Fixed reported crashes in playback sessions, downloads, update notifications, Spotify sign-in and artist navigation.

## 1.2.8

Downloads that keep their covers offline, Autoplay without a connection, and your full Top Songs list.

**New**
- Top Songs in Listening Stats opens the full list, with how many times you played each song.
- Autoplay keeps going without a connection, using your downloaded and on-device songs, same artist first.

**Improved**
- Downloaded songs keep their covers, even offline and after a phone cleaner empties storage.
- Less battery use while music plays with a Shiny widget on the home screen.
- Simpler Settings: shorter text in Downloads & Storage, Library & Home, Now Playing and Playback, and Advanced is hidden.

**Fixed**
- Song counts on Home and in Library now match the Liked and Downloaded pages.
- Signing in to YouTube no longer starts over on some phones.
- Lists say "1 song" instead of "1 songs".

## 1.2.7

A calmer, roomier queue, and playlists that play all the way through.

**New**
- Redesigned Up Next: one list with the song playing now highlighted, songs you've played above it and what's next below.
- Queue mode gives the list the whole screen on a dark background, with play and pause in the header.
- Every song in the queue has a menu with Play Next, Remove from Queue and Clear upcoming songs, and you can undo a removal or a clear.

**Improved**
- Long playlists now load in full, even with Autoplay off, instead of stopping after 50 songs.
- Shuffle keeps its order when songs are added, and stays in sync as more of a playlist loads.
- Shuffle, Repeat and Autoplay sit together at the top of the queue, with clear labels.
- Long queues show their songs a page at a time, so the queue opens quickly.
- Reorder songs by long-pressing and dragging them.

**Fixed**
- Songs were sometimes skipped or played twice when you started a playlist while it was still loading.
- The queue could show the same songs twice for a moment after you picked a song.

## 1.2.6

A cleaner Home and more dependable playback controls.

**Improved**
- Cleaner Home: the Your Week summary, Surprise Me card, and mood-selection section are gone.
- Improved Shuffle: shuffle behavior and queue synchronization are more reliable.
- Better Repeat Controls: repeat-mode handling is more consistent while tracks finish or change.
- Autoplay Improvements: automatic track selection and playback behavior are more dependable.
- Queue Improvements: playback modes and queue controls stay synchronized.

## 1.2.5

A rebuilt Shiny: a new design on every screen, friends and Discord, and an appearance you can make your own.

**Highlights**
- **A new look, everywhere.** Home, Library, Search, Now Playing and Settings were rebuilt with one design, from the type to the way pages move.
- **Listen with friends.** Add friends, see what they're playing, share a profile page, and let people listen along from your Discord status.
- **Appearance, your way.** Atmosphere, artwork glow, accent colour, material, page transitions and interface size, with a live preview as you change them.

**New**
- Home learns from your very first play.
- Charts follow your country. Pick another country or the global chart in *Settings → Library & Home*.
- Smart Shuffle.
- Music sources: choose which folders count as music. Voice notes, recordings and system sounds are left out.
- Choose a download folder, so downloads stop taking up Shiny's own storage.
- Export songs as MP3, then share them with any app.

**Improved**
- Shiny opens faster, and songs start playing sooner.
- Crossfade waits until the next song is ready, so a transition never stalls part-way.
- Song details only show what a song actually has.
- Privacy, Downloads & Storage and About are simpler and clearer.

**Fixed**
- Lyrics stay in time after you seek.
- Songs you'd already played no longer download again every time Shiny restarts.
- Opening a song from another app no longer gets replaced by your previous queue.
- The first song of a new queue now gets the next one ready in time.
