# Monitors and the command line

A monitor repeats the scan of a domain, compares each run with the earlier ones and tells you what changed. Create
one in the Monitors screen (bell icon on the home screen).

## When monitors run

- **Desktop, app open:** once a minute the app checks which monitors are due. A monitor that missed its time runs once
  when the app opens; missed runs do not pile up.
- **Desktop, app closed:** nothing runs unless you schedule `inviscan --monitors` in your system, as shown below.
- **Android:** the system wakes the app about every 30 minutes, with a network connection. It decides the exact time,
  may delay it to save battery and stops the work after about 10 minutes. A scan that was cut continues the next time,
  from the first stage that did not finish. A single stage that needs more than 10 minutes in the background never
  finishes: after a few cuts at the same stage the run is marked as failed, and you can resume it from the history with
  the app open.

Each run is a normal scan: it goes through the queue, appears in the history and writes its own folder. Nothing deletes
old scans, so a short interval fills the history quickly.

## Testing windows

A profile can have a testing window: days, opening and closing times, and a time zone. A monitor can have its own window
too, and then it runs only while both are open.

- A monitor that is due outside the window runs at the first check after it opens. On the desktop that is within a
  minute, or at your next `--monitors`; on Android it depends on when the system wakes the app, about every 30 minutes,
  so avoid windows shorter than about two hours there.
- When the window closes, a running scan stops, is marked as interrupted and continues in the next window from the first
  stage that did not finish. A stage that needs more time than the window lasts never finishes: after a few windows the
  run is marked as failed.
- "Run now" outside the window asks for a confirmation, which is recorded in the audit and covers only that run.

## What the app refuses to run

- Active stages without the authorization you give when you create the monitor. It covers every run until you pause or
  delete the monitor, and its text and time go into the audit record of each scan.
- Active stages when a secret header of the profile has no value. Those values are never written to disk, so after the
  app restarts you must open the profile and fill them in again. This means that `--monitors` cannot run active stages
  with a profile that has secret headers.
- A monitor whose profile was deleted, or a domain outside the scope of the profile.

A refused run sends no traffic, shows the reason in the Monitors screen and is tried again at the next interval.

## Command line

```
inviscan --monitors
inviscan --scan example.com --profile "My program"
inviscan --scan example.com --profile <id> --preset quick --authorized
inviscan --list-profiles
```

`--scan` uses the passive preset unless you choose another one. Any other preset contacts the target, so it needs
`--authorized`: you confirm that you are authorized to test the domain, and this is recorded in the audit.

If the profile has a testing window and it is closed, `--scan` does not run. If it closes in the middle, the scan stops
and can be resumed in the app. With `--outside-window` the window is ignored, and this is recorded in the audit.

| Exit code | Meaning |
|---|---|
| 0 | Everything finished, stopped because the window closed (`--monitors` only), or there was nothing to do |
| 1 | A scan failed or was interrupted |
| 2 | Wrong options, unknown profile, domain out of scope or missing authorization |
| 3 | `--scan` only: InviScan is already open |
| 4 | `--scan` only: outside the testing window of the profile |

Only one InviScan runs at a time. If the window is open, `--monitors` exits with 0, because the monitors already run
there. If you open the window during a scheduled scan, it waits for the scan to finish.

In the examples below, `/opt/inviscan/bin/inviscan` is where the `.deb` package installs the app. Run the job as your
own user, not as root: the monitors, the profiles and the history belong to your user.

## systemd (Linux)

`~/.config/systemd/user/inviscan-monitors.service`:

```ini
[Unit]
Description=InviScan monitors

[Service]
Type=oneshot
ExecStart=/opt/inviscan/bin/inviscan --monitors
```

`~/.config/systemd/user/inviscan-monitors.timer`:

```ini
[Unit]
Description=Run the InviScan monitors that are due

[Timer]
OnCalendar=*:0/30
Persistent=true

[Install]
WantedBy=timers.target
```

```bash
systemctl --user daemon-reload
systemctl --user enable --now inviscan-monitors.timer
journalctl --user -u inviscan-monitors.service   # output of the last runs
loginctl enable-linger                           # optional: also run while you are logged out
```

If you stop the service in the middle of a scan, the next run continues it.

## cron (Linux)

```
*/30 * * * * /opt/inviscan/bin/inviscan --monitors >> "$HOME/.inviscan-monitors.log" 2>&1
```

cron has no desktop session, so there are no notifications. The result is in the log and in the Monitors screen.

## launchd (macOS)

`~/Library/LaunchAgents/io.github.romulofer.inviscan.monitors.plist`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>io.github.romulofer.inviscan.monitors</string>
  <key>ProgramArguments</key>
  <array>
    <string>/Applications/inviscan.app/Contents/MacOS/inviscan</string>
    <string>--monitors</string>
  </array>
  <key>StartInterval</key><integer>1800</integer>
</dict>
</plist>
```

```bash
launchctl bootstrap gui/$(id -u) ~/Library/LaunchAgents/io.github.romulofer.inviscan.monitors.plist
```

## Windows

Create a task in the Task Scheduler that runs `inviscan.exe --monitors` every 30 minutes, only when you are logged on.
The Windows package has no console, so the output is not visible: check the Monitors screen.
