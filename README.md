# OffGrid Courses

Send tracks, routes and waypoints to your Garmin watch. Works without internet, far from any phone signal, when you are offline in the backcountry.

OffGrid Courses talks to the watch directly. Garmin Connect stays installed and keeps working alongside it.
No need for Garmin Explore, and nothing to install on the watch: no Connect IQ app required.

<table>
  <tr>
    <td><img src="docs/screenshots/1-home.jpg" width="240" alt="Home: transfer a file or add a waypoint"></td>
    <td><img src="docs/screenshots/2-review.jpg" width="240" alt="A three-day file: map, elevation profile and the courses to send"></td>
    <td><img src="docs/screenshots/3-course-details.jpg" width="240" alt="Course details: name, pacing and turn instructions"></td>
  </tr>
  <tr>
    <td align="center"><sub>Transfer files and waypoints</sub></td>
    <td align="center"><sub>Send individual courses</sub></td>
    <td align="center"><sub>Edit course details</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/4-waypoints.jpg" width="240" alt="A course with a selected waypoint shown on the map and the elevation profile"></td>
    <td><img src="docs/screenshots/5-edit-waypoint.jpg" width="240" alt="Waypoint editor with Swiss coordinates"></td>
    <td><img src="docs/screenshots/6-settings.jpg" width="240" alt="Settings: watch, pacing profiles, units and log"></td>
  </tr>
  <tr>
    <td align="center"><sub>Preview and include waypoints in your course</sub></td>
    <td align="center"><sub>Add and edit waypoints with smart paste option</sub></td>
    <td align="center"><sub>Settings screen</sub></td>
  </tr>
</table>

## Features

- **Tracks and routes become courses** on the watch, with an elevation profile and an expected
  time from the selected pacing profile.
- **Waypoints** go to the watch's saved locations. Waypoints within 50 m of a course become named
  points included in a course. Named points can be announced by the watch as you approach them.
- **Turn instructions:** optional, the watch can alert you where to pay attention.
- **Preview before sending:** each course on a small map with its elevation profile. The waypoint locations
  can be reviewed by selecting them.
- **Add a waypoint by hand:** type or (smart) paste coordinates in WGS 84 (lat/lon) or the Swiss grid
  (LV95 and LV03).
- **Metric or imperial:** km and m, or miles and feet. The app starts with what the phone's region uses;
  change it under Settings › Units. Updating from a version before 1.1 keeps metric.
- **Works fully offline, with minimal permissions:** no internet permission, no location permission, no account.

## Requirements

- An Android phone with Android 8.0 or newer.
- A Garmin watch that is already paired with the phone through Garmin Connect.

**Tested:** Forerunner 945 and fēnix 7.

**Expected to work, not tested yet.** These watches have course navigation and use the same
Bluetooth protocol as the tested ones, as far as the
[Gadgetbridge project](https://gadgetbridge.org/basics/topics/garmin/) knows:

| Family | Models |
|---|---|
| Forerunner | 245, 245 Music, 255, 255 Music, 255S, 255S Music, 265, 265S, 645 Music, 735XT, 745, 935, 955, 965 |
| fēnix (Fenix) | fēnix 5, 5 Plus, 5X Plus, fēnix 6, 6 Pro, 6S Pro, 6X Pro (also Solar and Sapphire), fēnix 7S, 7X, 7 Pro, 7S Pro, 7X Pro, fēnix 8 |
| epix and Enduro | epix (Gen 2), epix Pro, Enduro, Enduro 3 |
| Instinct | Instinct, Instinct Solar, Instinct Tactical, Instinct Solar Tactical, Instinct 2, 2 Solar, 2 Soltac, 2S, 2S Solar, 2S Surf, 2X Solar, 2X Tactical, Instinct 3, Instinct 3 Tactical, Instinct Crossover |
| Other outdoor watches | tactix 7, tactix 8, quatix 8, Descent Mk3 |
| Edge bike computers | Edge 130, 130 Plus, 540, 840, 1040, Explore, Explore 2 |

**Quick check for any other Garmin:** if your watch has Navigation › Courses, it will most likely
work. Some Venu and vívoactive (Vivoactive) models have courses and some do not: check the
Navigation menu. Watches without course navigation, such as Lily, vívomove, vívosmart and Swim 2,
are not expected to work.

Some older models use an older connection method, which the app supports but has never tried on
a real watch.

Whatever you have, please [report how it went](#reporting-problems), working or not, so this list
can say "tested".

## Instructions

1. **Install the app** and open it. Allow Bluetooth access when asked: the app only uses it to
   reach the watch you already paired.
2. **Choose your watch** from the devices paired with the phone. You can change it later in Settings.
3. **Transfer a file:** tap *Transfer file*, or share a file to OffGrid Courses from another app.
   Or tap *Add waypoint* to type or paste a position.
4. **Check and send:** tick what you want on the watch. Tap a name to see it on the map and
   elevation profile; tap › to change a course's name, pacing or turn instructions. Then tap *Send*.
   The bar turns green when everything has arrived, and stays until you tap *Done* or change
   something.
5. **Find it on the watch:** courses under Navigation › Courses, waypoints under Navigation ›
   Saved Locations.

## Supported files and coordinates

| Source | What the app reads |
|---|---|
| GPX | Tracks, routes and waypoints, with heights |
| KML and KMZ | Lines and points, for example from Swiss Maps or Google Earth |
| AlpineQuest | Routes (.rte) and waypoint sets (.set); other AlpineQuest files: export them as GPX |
| Map apps | A location opened with OffGrid Courses (a geo: link), for example from AlpineQuest, or from OsmAnd via Share › Geo: |
| Copied text | Copied text that contains a geo: link, using *Paste coordinates* in Add waypoint. Google Maps links work after converting them with the free app [GeoShare](https://f-droid.org/packages/page.ooooo.geoshare/), which needs internet for that step. |
| Typed or pasted | WGS 84 as decimal degrees (`46.83288, 8.93419`), degrees and minutes (`N 46° 49.973′ E 8° 56.051′`) or degrees, minutes and seconds (`N 46° 49′ 58.37″ E 8° 56′ 3.08″`); Swiss grid LV95 (`2714094, 1187946`) or LV03 (`714094, 187946`) |

Files are recognised by their contents, not their names.

## Good to know

- **Garmin Connect sometimes needs the watch for a moment,** for example while it syncs. The app
  then waits until it is done.
- **Gadgetbridge cannot be connected at the same time.** The watch lets only one app at a time use
  its data channel, and Gadgetbridge reconnects as soon as it can. Uninstall it, or stop it from
  reconnecting, before using OffGrid Courses. Do not use Gadgetbridge's "Delete device": that also
  removes the phone's Bluetooth pairing, which Garmin Connect needs.

## Privacy

- Uses the Bluetooth pairing Garmin Connect already made. It never scans, never pairs and never
  asks for your location.
- Opens its own channel on the watch, next to Garmin Connect's, and only uses that.
- Never downloads, deletes or archives anything on the watch, so Garmin Connect's data is untouched.
- No internet permission, no analytics, no background services.
- Waypoints you add yourself are kept on the phone until you send or remove them.
- A small log on the phone keeps what happened in this session and the one before. Nothing leaves
  the phone unless you share it.

## Pacing

The expected time on the watch, and the virtual partner, follow the pacing profile you choose
for a course. The app comes with four:

| Profile | On the flat | Up per hour | Down per hour |
|---|---|---|---|
| Flat (default) | 5 km/h | elevation ignored | |
| DAV (DIN 33466) | 4 km/h | 300 m | 500 m |
| SAC | 4 km/h | 400 m | 800 m |
| Ski touring | 4 km/h | 300 m | 1200 m |

All of them can be changed, removed and added to under Settings › Pacing profiles, each with customizable
breaks.

When climbing counts, the DIN 33466 method is used: horizontal and vertical times are worked out
separately, and half the smaller is added to the larger. Climb and descent count only changes of
at least 5 m. Short gaps in a track's heights are filled from the points around them; when longer
parts have no heights, the app says so and leaves climbing out. The time is spread over the course
by effort, so steep parts get more of it.

## Languages

English, German, French, Italian, Dutch and Spanish, following the phone's language. On Android 13
and newer, the app's language can also be set on its own under Settings › Apps › OffGrid Courses ›
Language. Corrections are welcome, especially for the watch's menu names.

## Installing

- **GitHub:** download the APK from the [Releases](https://github.com/nuthand/OffGridCourses/releases) page.
- **F-Droid:** planned.

## Reporting problems

Please open an [issue](https://github.com/nuthand/OffGridCourses/issues) and include:

- your watch model and its software version (Settings › Watch details in the app),
- your phone and its Android version,
- what you did and what happened,
- the log: turn on Settings › Debug log, repeat what went wrong, then Settings › Share log and attach
  the file. The log holds the names of the files you opened and, with Debug log on, everything
  sent to the watch, positions included. Have a look at it before attaching it if that matters
  to you.

## Credits

The relevant Garmin protocol code is ported from [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge),
the free and open source companion app for wearables. Their reverse-engineering work and their
[protocol documentation](https://gadgetbridge.org/internals/specifics/garmin-protocol/) made this
app possible. Ported files keep their original copyright headers and say that they were modified.

Garmin, Forerunner, Garmin Connect, Garmin Explore and Connect IQ are trademarks of Garmin Ltd. This project is not affiliated
with or endorsed by Garmin.

## Licence

GNU Affero General Public License v3.0 or later. See [LICENSE](LICENSE).
