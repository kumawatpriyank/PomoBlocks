# PomoBlocks Cross-Platform Functionality Spec

This document captures the functional behavior of the existing PomoBlocks app so it can be rebuilt for another platform, especially iPhone.

It is intentionally not a UI specification. Do not copy Mudita Compact layout, E-ink presentation, screen sizes, monochrome styling, button placement, or Android-specific controls. Recreate the product behavior using native iPhone interaction patterns.

## Product Intent

PomoBlocks is a local-first focus and progress tracker built around projects. A user can track focus blocks with timers, track recurring weekly work, or track non-timer completions with a manual counter.

Core product principles:

- Store all user data locally on the device.
- Do not require accounts, cloud sync, network access, ads, analytics, or third-party tracking.
- Preserve history indefinitely unless the user deletes or imports over it.
- Let users understand whether each project is on pace, behind, or ahead.
- Support exporting and importing all user-created project data.

## Out Of Scope For The iPhone Rebuild

Ignore or redesign these Mudita-specific implementation details:

- E-ink display refresh behavior.
- Android screen wake flags.
- Android exact alarm APIs.
- Android haptic setting names.
- Current visual layout, charts, typography, icon buttons, page counts, and device-specific navigation.
- Android build flavors and package names, except for understanding the trial/paid product behavior.

The iPhone version should still implement equivalent timer completion, persistence, notifications or alarms, reporting, backup, and local privacy behavior.

## Project Types

The app supports three project types:

- Timer deadline project: a focus timer project with a total goal and optional target date.
- Timer weekly project: a focus timer project with a weekly target and no final deadline.
- Counter deadline project: a manual completion counter with a total goal and optional target date.

All project types should support:

- Creation.
- Editing.
- Progress totals.
- Pace calculations.
- Reports.
- Trend calculations.
- Active and archived states.
- Pinning.
- Priority.
- Export and import.
- Historical data preservation.

## Core Data Model

### Project

Each project stores:

- `id`: stable local identifier.
- `name`: user-entered name, unique after trimming.
- `icon`: optional symbolic marker. For iPhone this can be replaced with any native project marker or omitted if not part of the new product.
- `createdAt`: timestamp in epoch milliseconds.
- `archived`: boolean.
- `pinnedHome`: boolean.
- `priority`: integer from 1 to 5, clamped into range.
- `projectType`: derived from the legacy booleans below.
- `goalCount`: total target count. Legacy field name is `goalPomodoros`.
- `targetDate`: local date string in `yyyy-MM-dd`, empty when unset.
- `weeklyTarget`: target count per week for weekly timer projects.
- `counterUnit`: noun for counter projects, default `times`.

Timer projects also store:

- `focusMinutes`.
- `breakMinutes`.
- `longBreakMinutes`.
- `longBreakEvery`.
- `autoStartNext`.
- `soundEnabled`.

Legacy project type mapping:

- `counterProject == true` means `counter_deadline`.
- `counterProject == false` and `weeklyProject == true` means `timer_weekly`.
- `counterProject == false` and `weeklyProject == false` means `timer_deadline`.

Default project draft values in the current app:

- `focusMinutes = 15`.
- `breakMinutes = 5`.
- `longBreakMinutes = 15`.
- `longBreakEvery = 4`.
- `goalCount = 200`.
- `weeklyTarget = 7`.
- `counterUnit = times`.
- `autoStartNext = false`.
- `soundEnabled = true` for timer projects.
- `priority = 3`.

Validation limits from the current implementation:

- `focusMinutes`: 1 to 240.
- `breakMinutes`: 1 to 120.
- `longBreakMinutes`: 1 to 240.
- `longBreakEvery`: 1 to 12.
- `goalCount`: 0 to 100000.
- `weeklyTarget`: 1 to 1000.
- `priority`: 1 to 5.

Preset timer settings:

- Light focus: 15 focus, 5 short break, 15 long break.
- Deep focus: 25 focus, 5 short break, 15 long break.
- Custom: any valid user-entered timer values.

### Timer Session

Each completed work interval creates one session record:

- `id`.
- `projectId`.
- `startedAt`: epoch milliseconds.
- `endedAt`: epoch milliseconds.
- `completedDate`: local `yyyy-MM-dd` date based on `endedAt`.
- `workMinutes`: the focus length for that project at completion time.
- `mood`: optional reflection value, currently `Good`, `Okay`, `Hard`, or empty.
- `note`: optional trimmed note, capped to 120 characters by the current app.

Break intervals never create session records.

### Counter Event

Each manual counter adjustment creates one event:

- `id`.
- `projectId`.
- `happenedAt`: epoch milliseconds.
- `completedDate`: local `yyyy-MM-dd` date based on `happenedAt`.
- `delta`: normally `+1` or `-1`.

Counter totals are calculated as:

```text
counterTotal = max(0, sum(delta for project))
```

Negative events are corrections. They stay in history, but they do not count as positive completions when calculating recent completion gaps.

### App Settings

The functional settings to carry over are:

- `weekStartDay`: default Monday. Used for current week, last week, trends, and weekday reporting.
- `smartHome`: default enabled. Used for project ordering and suggestions.

Android-specific settings that can be omitted or redesigned:

- Timer screen refresh interval.
- Button feedback mode.

### Timer Runtime State

The active timer state should persist so the app can recover after backgrounding, force close, or device sleep:

- Selected `projectId`.
- Current mode: `WORK`, `SHORT_BREAK`, or `LONG_BREAK`.
- `running`.
- `durationMs`.
- `remainingMs`.
- `finishAtWallMs`.
- `sessionStartedAt`.
- Last handled finish timestamp to prevent duplicate completion.

## Project Lifecycle

### Create Project

The user can create any of the three project types.

Creation behavior:

- Trim the project name.
- Use `New Project` if the name is empty.
- Reject duplicate names.
- Set `createdAt` to the current timestamp.
- For counter projects, disable timer-only auto-start and sound behavior.
- After creation, select the new project.
- For timer projects, initialize the timer to a work interval.
- For counter projects, no timer should run.

### Edit Project

The user can edit:

- Name.
- Project marker/icon.
- Project type.
- Timer preset or custom timer lengths.
- Long break cadence.
- Goal count.
- Target date.
- Weekly target.
- Counter unit.
- Auto-start behavior.
- Sound behavior.
- Priority.
- Pin state.

Editing behavior:

- Preserve the existing project `id` and `createdAt`.
- Preserve `archived` and `pinnedHome` unless explicitly changed.
- Reject duplicate names.
- Reset the timer when timer settings change.
- Stop the timer when a project becomes a counter project.

### Archive, Restore, And Delete

Archive behavior:

- Archiving marks a project complete or inactive.
- Archived projects stay in storage.
- Archived projects keep their sessions and counter events.
- Archived projects can be restored.

Delete behavior:

- Deleting a project permanently removes the project.
- Deleting also removes all sessions and counter events for that project.

### Pinning And Priority

Pinning:

- A pinned active project is placed before unpinned projects in smart project ordering.

Priority:

- Priority is an integer from 1 to 5.
- Project status views sort active projects by priority descending, then name ascending.

## Timer Behavior

### Timer Modes

Timer projects cycle through:

- `WORK`.
- `SHORT_BREAK`.
- `LONG_BREAK`.

Mode duration:

```text
WORK duration = focusMinutes
SHORT_BREAK duration = breakMinutes
LONG_BREAK duration = longBreakMinutes
```

Durations are enforced at a minimum of 1 minute.

### Start And Pause

When starting:

- Mark the timer as running.
- Set `finishAtWallMs = now + remainingMs`.
- If the mode is `WORK`, set `sessionStartedAt = now`.
- Schedule a completion alarm/notification using the native platform mechanism.
- Persist timer state.

When pausing:

- Set `remainingMs = max(0, finishAtWallMs - now)`.
- Mark the timer as not running.
- Clear the finish time.
- Cancel the scheduled completion alarm/notification.
- Persist timer state.

### Stop Or Reset

Stopping/resetting a timer:

- Marks it not running.
- Resets `remainingMs` to the current mode duration.
- Clears `finishAtWallMs`.
- Clears `sessionStartedAt`.
- Cancels scheduled completion.
- Persists timer state.

### Skip Break

Skipping only applies to `SHORT_BREAK` or `LONG_BREAK`.

Skip behavior:

- Set mode to `WORK`.
- Reset duration and remaining time to the focus duration.
- Stop the timer.
- Clear finish and session timestamps.
- Cancel scheduled completion.
- Persist timer state.

### Work Completion

When a work interval finishes:

- Ensure the finish event has not already been handled.
- Record exactly one session.
- Use `sessionStartedAt` when available.
- Fallback `startedAt = endedAt - focusMinutes`.
- Set `completedDate` from the local date of `endedAt`.
- Store `workMinutes = focusMinutes`.
- Play the completion sound if enabled and device audio is available.
- Determine the next timer mode from today's completed work count after recording the session.

Long break cadence:

```text
todayCount = completed work sessions for this project on today's local date
cycle = max(1, longBreakEvery)
if todayCount % cycle == 0:
    nextMode = LONG_BREAK
else:
    nextMode = SHORT_BREAK
```

### Break Completion

When a short or long break finishes:

- Do not record a session.
- Play the completion sound if enabled and device audio is available.
- Set the next mode to `WORK`.

### Auto-Start

If `autoStartNext` is enabled:

- Immediately start the next interval after any interval completion.
- Set a new finish timestamp.
- For the next work interval, set a new `sessionStartedAt`.
- For breaks, clear `sessionStartedAt`.
- Schedule the next completion.

If `autoStartNext` is disabled:

- Prepare the next interval but leave it stopped.
- Clear finish and session timestamps.

### Sounds

The current sound behavior:

- Work completion plays one gong.
- Break completion plays two gongs, separated by about 500 ms.
- Sounds do not play when `soundEnabled` is false.
- Sounds do not play when the media volume is zero.
- Sound failures are ignored and should not crash the app.

For iPhone, use an equivalent local completion sound or system notification sound.

### Duplicate Completion Protection

The app stores the last handled finish timestamp.

If an alarm/notification and foreground timer both observe the same finish:

- Only the first handler records the session.
- Later handlers reload state or exit without adding another session.

## Block Reflection

After a work session is recorded, and only when `autoStartNext` is disabled, the app offers an optional reflection for the completed session.

Reflection behavior:

- Associate the reflection with the newly created session.
- Mood can be one of `Good`, `Okay`, `Hard`, or empty.
- Note is optional and trimmed.
- Note is capped to 120 characters.
- Saving writes mood and note to the session.
- Skipping clears mood and note.

## Counter Behavior

Counter projects do not use the timer.

Supported behavior:

- Add `+1` completion.
- Add `-1` correction.
- Do not allow displayed total to go below zero.
- If total is already zero, block `-1`.
- Store every nonzero delta as a dated event.
- Show or calculate recent event history newest first.
- Calculate recent positive-completion gaps using only events where `delta > 0`.

Recent positive gap:

```text
gapDays = daysBetween(previousPositive.completedDate, newestPositive.completedDate)
```

## Progress And Pace Calculations

### Completed Count

Timer projects:

```text
completedCount = count(session records for project)
```

Counter projects:

```text
completedCount = max(0, sum(counter event deltas for project))
```

For a date range:

```text
timerCount = count(sessions where completedDate is in range)
counterCount = max(0, sum(counter deltas where completedDate is in range))
```

### Remaining Count

For deadline projects:

```text
remaining = max(0, goalCount - completedCount)
```

For weekly projects:

```text
remainingForCurrentWeek = max(0, weeklyTarget - completedThisWeek)
```

### Planned Weekly Target For Deadline Projects

Used for trend calculations:

```text
totalProjectDays = days from createdAt date through targetDate, inclusive
plannedWeeklyTarget = goalCount / max(1, totalProjectDays / 7)
```

If the project has no goal or no target date, planned weekly target is zero.

### Recommended Daily Target

For weekly projects:

```text
recommendedDaily = weeklyTarget / 7
```

For deadline projects:

```text
daysLeft = days from today through targetDate, inclusive, minimum 1
recommendedDaily = remaining / daysLeft
```

If there is no target date or nothing remains, recommended daily is zero.

### Needed Count For N Days

For deadline projects:

```text
daily = recommendedDaily
if daily >= 1:
    needed = ceil(daily * days)
else:
    needed = floor(daily * days)
needed = clamp(needed, 0, remaining)
```

For weekly projects:

```text
daily = weeklyTarget / 7
if daily >= 1:
    needed = ceil(daily * days)
else:
    needed = floor(daily * days)
needed = max(0, needed)
```

This behavior intentionally avoids requiring tiny fractional goals every day.

### Due By Today Within A Period

For a selected period:

```text
periodTarget = needed count for the full period
elapsedDays = days from period start through today, clamped to the period
daily = recommendedDaily
due = ceil(daily * elapsedDays) when daily >= 1
due = floor(daily * elapsedDays) when daily < 1
due = clamp(due, 0, periodTarget)
```

### Pace Status

```text
if done > due:
    Ahead by done - due
elif done < due:
    Behind by due - done
else:
    On track
```

## Reports

Reports are generated for:

- All active projects combined.
- One selected project.

Supported report periods:

- Current week.
- Last week.
- Current month.
- Custom start and end date.

Current week and last week use the user's `weekStartDay`.

For each report, calculate:

- `done`: completed count in the selected period.
- `target`: expected count for the selected period.
- `remaining`: `max(0, target - done)`.
- `percent`: `100` if target is zero and done is greater than zero, otherwise `min(100, round(done * 100 / target))`.
- `targetByToday`: expected count through the progress date.
- `doneByToday`: completed count through the progress date.
- `onTrack`: `doneByToday >= targetByToday`.
- `timeNeeded`: for timer projects, `remaining * focusMinutes`; for counter projects, no time estimate.
- `totalTime`: sum of `workMinutes` for timer sessions in the report range.

Progress date:

- If today is before the report range, use the start date.
- If today is after the report range, use the end date.
- Otherwise use today.

All-project reports:

- Include active projects only.
- Combine timer blocks and counter units into generic completed items for summary totals.
- Preserve project-specific units in project-level reports.
- Sum timer work minutes only from timer projects.
- Count how many active projects are on track.

Daily report rows:

- Timer rows count completed sessions by date.
- Counter rows sum counter deltas by date, clamped to zero.
- All-project daily rows combine timer and counter rows for each date.

Range aggregation supported by the current app:

- Short ranges can be shown by day.
- Medium ranges can be summarized by week.
- Longer ranges can be summarized by month.
- Very long ranges can be summarized by year.

## Project Status And Trends

### Project Status

For each active project in a selected report range:

- Calculate done, target, remaining, percent, done by today, and due by today.
- Calculate status text using the pace status rules.
- Sort by priority descending, then name ascending.

### Weekly Completion Rates

Trend uses up to the latest 8 active weeks.

For each active week:

```text
expected = plannedWeeklyTarget * activeDaysInWeek / 7
rate = completedCountInWeek / expected
```

Active project days:

- The first active week starts at project creation date.
- Deadline project trend stops at the target date if the target is in the past.
- Weekly project trend continues through the current week.
- Partial weeks use only active days.

If fewer than 2 usable weekly rates exist:

```text
Trend new
```

Otherwise calculate simple linear regression over the weekly rates:

```text
x = week index, starting at 0
y = weekly completion rate
slope = covariance(x, y) / variance(x)
percentPerWeek = round(slope * 100)
```

Trend labels:

```text
abs(percentPerWeek) < 5 -> Trend steady
percentPerWeek >= 5 -> Trend up +N%/wk
percentPerWeek <= -5 -> Trend down -N%/wk
```

### Trend Score Summary

For compact project trend summaries, use up to the latest 5 weekly rates and convert each to a percent score:

```text
score = max(0, round(rate * 100))
```

Summary behavior:

- If no weekly trend data exists, say there is no weekly trend yet.
- Current score is the latest score.
- If latest minus first score is at least `10`, direction is improving.
- If latest minus first score is at most `-10`, direction is slowing.
- Otherwise direction is steady.
- Current score `>= 110` means ahead.
- Current score `>= 90` and `< 110` means on track.
- Current score `< 90` means behind.

## Insights

Insights are based on timer sessions only. Counter events do not feed these insight calculations in the current app.

### Best Day

For all sessions or one selected project:

- Count sessions by weekday using `startedAt`.
- Pick the weekday with the highest count.
- Default tie behavior follows the current scan order, starting from Monday.

### Best Time Window

For all sessions or one selected project:

- Divide the day into 8 windows of 3 hours each.
- Count sessions by `startedAt` hour.
- Pick the window with the highest count.

Windows:

- 12 AM to 3 AM.
- 3 AM to 6 AM.
- 6 AM to 9 AM.
- 9 AM to 12 PM.
- 12 PM to 3 PM.
- 3 PM to 6 PM.
- 6 PM to 9 PM.
- 9 PM to 12 AM.

### Work Rhythm

For all sessions or one selected project:

- If fewer than 4 sessions exist, report that there is not enough rhythm data.
- Count sessions by weekday.
- Early week count is Monday, Tuesday, Wednesday.
- Late week count is Thursday, Friday, Saturday, Sunday.
- If early week is greater than or equal to late week, the rhythm is early-week.
- Otherwise the rhythm is late-week.

### Period Productivity

For a selected report period:

- Count sessions by weekday.
- Count sessions by broad time period: morning before noon, afternoon before 6 PM, night after 6 PM.
- Report the most productive weekday and broad time period.
- Respect the user's week-start setting when ordering weekday counts.

## Smart Project Ordering

When showing active projects, the app can order them intelligently.

Ordering behavior:

1. Pinned projects first.
2. If smart ordering is enabled, add the project that best fits the current weekday and 3-hour time window based on historical session starts.
3. If smart ordering is enabled, add the project most behind today's due count.
4. Add the remaining projects sorted by most recent activity, then name.

Best project for now:

- Determine current weekday.
- Determine current 3-hour time window.
- Count historical timer sessions for each candidate project in the same weekday and time window.
- Pick the candidate with the highest count above zero.

Most behind project:

- For each candidate, calculate today's due count.
- Calculate today's completed count.
- Score is `max(0, dueToday - doneToday)`.
- Pick the highest score above zero.

Recent activity:

- Timer projects use the latest session end time.
- Counter projects use the latest counter event time.

Archived projects do not use smart ordering in the current app.

## Daily Quote

The current app includes a local quote list.

Quote behavior:

- Choose one quote per local date.
- Selection is deterministic for the date.
- The user can manually shuffle by applying an in-memory offset.
- The shuffle offset is not persisted in the current implementation.

Suggested algorithm:

```text
seed = hash(localDate yyyy-MM-dd)
mixed = xorshift(seed) + quoteOffset
quoteIndex = positiveModulo(mixed, quoteCount)
```

This is optional for the iPhone rebuild if daily quotes are not part of the desired product.

## Data Export And Import

### Export

Export returns human-readable text with a JSON payload marker:

```text
PomoBlock export
Projects: N
Blocks: N
Counters: N
Copy everything below when moving phones.

POMO_BLOCKS_DATA:{...json...}
```

The JSON root contains:

- `app`: currently `PomoBlock`.
- `version`: currently `1`.
- `exportedAt`: epoch milliseconds.
- `weekStartDay`.
- `projects`.
- `sessions`.
- `counterEvents`.

Project export fields:

- `id`.
- `name`.
- `icon`.
- `focusMinutes`.
- `breakMinutes`.
- `longBreakMinutes`.
- `longBreakEvery`.
- `goalPomodoros`.
- `targetDate`.
- `weeklyProject`.
- `weeklyTarget`.
- `counterProject`.
- `counterUnit`.
- `autoStartNext`.
- `soundEnabled`.
- `createdAt`.
- `archived`.
- `pinnedHome`.
- `priority`.

Session export fields:

- `id`.
- `projectId`.
- `startedAt`.
- `endedAt`.
- `completedDate`.
- `workMinutes`.
- `mood`.
- `note`.

Counter event export fields:

- `id`.
- `projectId`.
- `happenedAt`.
- `completedDate`.
- `delta`.

Export does not include:

- Current running timer state.
- Trial first launch date.
- Smart ordering setting.
- Diagnostics.
- Local usage counters.
- Platform-specific settings.

### Import

Import behavior:

- Accept either raw JSON or text containing the `POMO_BLOCKS_DATA:` marker.
- Parse all projects and sessions.
- Parse counter events when present.
- Default missing optional fields for backward compatibility.
- Require at least one project.
- Replace all current local projects, sessions, and counter events with the imported data.
- Restore `weekStartDay`, defaulting to Monday when missing.
- Reset the active timer after import.

Backward-compatible defaults:

- `icon = default marker`.
- `targetDate = empty`.
- `weeklyProject = false`.
- `weeklyTarget = 0`.
- `counterProject = false`.
- `counterUnit = times`.
- `autoStartNext = false`.
- `soundEnabled = true`.
- `createdAt = import time`.
- `archived = false`.
- `pinnedHome = false`.
- `priority = 3`.
- `mood = empty`.
- `note = empty`.
- `counterEvents = empty list`.

## Sample Data

The current app includes a sample-data loader for evaluating reports.

Sample data behavior:

- Replaces all current projects and history.
- Creates timer deadline projects.
- Creates a timer weekly project.
- Creates a counter deadline project.
- Adds historical sessions across different days and times.
- Adds historical counter events.
- Sets the app to the current-week report after loading.

For the iPhone rebuild, this can be implemented as a debug/demo feature or omitted from production.

## Trial And Paid Product Behavior

The current Android app has paid and trial editions.

Paid edition:

- No trial limit.

Trial edition:

- Starts on first launch.
- Stores `firstLaunchAt` locally.
- Trial lasts 14 calendar days by elapsed milliseconds.
- Days left is `max(0, 14 - elapsedDays)`.
- When days left reaches zero, the app locks.
- Local project and history data remain stored.
- Trial enforcement is local only and can be bypassed by clearing app data or reinstalling.

For iPhone, decide whether App Store distribution, TestFlight, subscriptions, paid app pricing, or no trial better matches the product strategy.

## Privacy And Local Storage

The existing app:

- Stores project data locally.
- Stores timer sessions locally.
- Stores counter events locally.
- Stores timer runtime state locally.
- Stores settings locally.
- Does not use accounts.
- Does not request internet access.
- Does not use Google Play Services.
- Does not use analytics.
- Does not use advertising SDKs.
- Does not transmit user data.

The iPhone version should preserve this privacy posture unless a deliberate product decision changes it.

## Diagnostics

The current app saves a short local crash clue.

Crash clue behavior:

- Store a compact description of the last known app area, timer mode, running state, remaining time, selected project, and action.
- On render failure, show a recoverable crash clue instead of a blank app where possible.
- On uncaught exception, save a compact crash summary.
- On alarm handler failure, save a compact alarm crash summary.
- Allow the clue to be copied manually.
- Avoid long stack traces in the user-facing clue.

The current app also stores local usage counts for app areas and actions to help diagnose what paths are used often. Because this is UI-adjacent and local-only, it can be omitted or redesigned for iPhone.

## Implementation Notes For iPhone

Use native iOS equivalents for:

- Local persistence: SwiftData, Core Data, SQLite, or a simple local database.
- Timer recovery: persisted finish timestamps plus app lifecycle handling.
- Completion while backgrounded: local notifications or platform-appropriate scheduling.
- Export/import: share sheet and paste/import flow.
- Sound: bundled local audio or system notification sound.
- Local date handling: calendar-aware local dates in `yyyy-MM-dd` for compatibility.

Avoid adding:

- Cloud sync unless explicitly requested.
- Accounts.
- Network-only entitlement checks.
- Analytics by default.
- UI choices copied from the Mudita Compact version.

## Acceptance Checklist

Project lifecycle:

- Create timer deadline project.
- Create timer weekly project.
- Create counter deadline project.
- Edit every project type.
- Reject duplicate project names.
- Archive and restore projects.
- Delete a project and verify history is removed.
- Pin and unpin a project.
- Set project priority.

Timer:

- Start, pause, resume, stop, and reset a work timer.
- Complete a work interval and verify exactly one session is recorded.
- Complete a short break and verify no session is recorded.
- Complete a long break and verify no session is recorded.
- Verify long break cadence after every `longBreakEvery` completed work sessions for the local day.
- Skip a break and return to work mode.
- Verify auto-start continues into the next interval.
- Verify non-auto-start prepares the next interval but leaves it stopped.
- Verify duplicate alarm/foreground completion does not create duplicate sessions.
- Verify timer state survives app backgrounding and relaunch.

Block reflection:

- Complete a work block with auto-start off.
- Save mood and note.
- Skip reflection.
- Verify saved reflection is exported and imported.

Counter:

- Add `+1`.
- Add `-1`.
- Prevent total from going below zero.
- Preserve positive and negative event history.
- Calculate recent positive-event gaps correctly.

Progress:

- Deadline project ahead, behind, and on track.
- Weekly project ahead, behind, and on track.
- Counter project ahead, behind, and on track.
- Very small fractional targets use floor behavior instead of requiring work every day.

Reports:

- All active projects combined.
- Single timer project.
- Single counter project.
- Current week.
- Last week.
- Current month.
- Custom range.
- Week-start preference affects weekly periods.
- Timer work minutes are summed correctly.
- Counter units are counted correctly.

Trends and insights:

- Fewer than two usable weeks returns new/no trend.
- Improving weekly rates show an upward trend.
- Declining weekly rates show a downward trend.
- Stable weekly rates show steady.
- Counter project trend uses counter events.
- Best day, best time window, and rhythm use timer sessions.

Data:

- Export includes all projects, sessions, counter events, reflections, archive state, pin state, priority, and week-start preference.
- Import restores the same data.
- Import replaces existing local data only after confirmation.
- Older exports without counter events, mood, note, pin state, or priority still import.

Privacy:

- App works without network.
- App works without account creation.
- No analytics or ads are present by default.
