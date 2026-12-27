# Trying Crew for Android on a test phone

Use the shared tools in `C:/Users/Arafeh/Projects/tools/android-emulator`, not adb with screen dumps and sleeps.
Each session gets a phone of its own, so nobody disturbs another one's test.

```
gradlew assembleDebug                                    # from the project folder, with JAVA_HOME = Android Studio's jbr
python <tools>/phone.py get                              # a clean light phone; prints its id
python <tools>/drive.py <id> --file docs/flow.txt        # the main flow: tabs, a long chat, asking, a file and back
python <tools>/drive.py <id> "tap desc=Board" "read"     # more steps; `read` prints the screen as text
python <tools>/phone.py stop <id>                        # always, when done
```

- **The made-up PC** is in the debug build only (`FakeLink`), so no account and no real PC is needed. Its states, themes and
  pages are set with `am start` extras; they are listed at `startsWith` in `app/src/debug/.../Links.kt`. For example:
  `"shell am start -n com.arafeh.crew/.MainActivity --es pc late"` or `--es open talk --es id <id>`.
- **Names carry their counts** ("Inbox, 5 new"), so match a part of them: `tap '~Inbox, '`.
- **`back` closes the keyboard first.** Use `hide` before it to leave a page.
- **The light phone** has no launcher, status bar, Settings app or Google services. For turning, the back gesture, "Remove
  animations", TalkBack, My Apps' real sign-in and anything in the status bar, use the full phone: `phone.py start`, one at a time.
- **A phone from `get` stops after 30 minutes without use** (adb commands and drive.py steps count, a forwarded port alone doesn't).
  For a longer wait: `get --idle 90`, `get --keep` or `keep <id>`. Still stop it yourself when done.
- **Before a plain `uiautomator dump`:** `drive.py <id> detach`.
- **Speed** is measured with the `bench` build (`gradlew readyBench`; align and sign the result), never with the debug one.
