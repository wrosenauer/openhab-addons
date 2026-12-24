# MyŠkoda Binding

This binding integrates Škoda connected cars through the **official MyŠkoda Public API**
(`https://public.api.connect.skoda-auto.cz`), released by Škoda in 2026 as the successor to the
previously unofficial, reverse-engineered MySkoda/Škoda Connect API.
The official developer documentation is available at <https://public.api.connect.skoda-auto.cz/docs>.

The binding currently supports version **1.3.0** of the API contract.

## Limitations

The official API is intentionally narrow. Compared to the MyŠkoda mobile app (or the older
unofficial API), this binding currently **cannot**:

- lock or unlock the vehicle
- honk & flash
- read trip statistics or maintenance/health data
- change charging settings other than the target state of charge, the charge mode and the maximum
  charge current (e.g. battery care mode or auto-unlock of the plug are read-only)
- edit the timers and preferred charging times of charging profiles - they are shown as read-only
  text (the profile settings - target state of charge, charge current, plug unlock, minimum state
  of charge - can be changed)
- change window heating or "air conditioning at unlock"
- receive live push updates - there is no MQTT/WebSocket channel, only polling

It **can** report vehicle status (doors, windows, lights, lock state), odometer, fuel/range
(combustion and hybrid), parking position, charging status and settings, air conditioning,
auxiliary heating and active ventilation. It can start/stop charging, air conditioning,
auxiliary heating and active ventilation, set the charging limit (target state of charge),
charge mode and maximum charge current, and change the settings of a charging profile.

Which data is available depends on what the vehicle supports. Channel groups for data a vehicle
does not support are removed from the thing (see
[Unsupported Data and Operations](#unsupported-data-and-operations)). Data that could not be
retrieved at the time of a poll keeps its last known values. A single value the vehicle does not
report is set to `UNDEF`.

## Rate Limits and Polling

Requests are rate-limited **per vehicle (VIN)**, currently to **20 requests per hour**. Škoda
states that this value is not final and may change; the binding follows the `RateLimit-*` and
`Retry-After` headers the API returns rather than a hard-coded limit. (The API changelog for
1.0.0 speaks of a limit "per key" - the binding tracks the quota per VIN as the documentation
describes, so one vehicle running out of requests does not block others on the same key.)

Every poll and every command counts against the quota, including requests that fail with a
server error. Requests rejected because of an invalid or expired key do not count.

There is no push channel, so the binding polls each vehicle every `refreshInterval` minutes.
The default of 15 minutes uses 4 of the 20 hourly requests and leaves the rest for commands.
The binding does **not** re-poll after sending a command - the updated state shows up on the
vehicle's next scheduled poll. When the quota is exhausted, the vehicle goes `OFFLINE` until the
quota replenishes.

## Supported Things

| Thing type | Description                                                                  |
|------------|------------------------------------------------------------------------------|
| `account`  | Bridge holding one MyŠkoda API key. One key can cover several vehicles.      |
| `vehicle`  | A single Škoda vehicle (VIN), configured under an `account` bridge.          |

The `account` bridge shows the key's expiry time as the `apiKeyExpiresAt` property. The
`vehicle` thing shows the vehicle's name and license plate as the `vehicleName` and
`licensePlate` properties.

## Discovery

There is no discovery. The API has no endpoint to list the vehicles an API key covers, so vehicle
things have to be added manually with their VIN.

## Obtaining an API Key

API keys are created and managed in the **MyŠkoda app**:

1. If you do not have the app yet, install it from <https://go.skoda.eu/myskoda> and sign in with
   your Škoda ID.
1. Open the API key management:
   - on the phone with the MyŠkoda app installed, open <https://go.skoda.eu/api-keys>, or
   - on a computer, open the [developer documentation](https://public.api.connect.skoda-auto.cz/docs)
     and scan the QR code shown under "Getting an API key" with your phone.
1. Create a new key and select the vehicle(s) it should cover.
1. Copy the key into the `apiKey` parameter of the `account` bridge.

A key only works for the vehicles selected when it was created, and it **expires**. The API has
no refresh mechanism - before the key expires (see the `apiKeyExpiresAt` property of the
bridge), create a new key in the app and update the bridge configuration. When the key has
expired, the bridge goes `OFFLINE` with a corresponding message.

## Bridge Configuration

| Parameter | Type | Description                                             |
|-----------|------|---------------------------------------------------------|
| `apiKey`  | text | The MyŠkoda API key, created in the app. Required.      |

## Thing Configuration

| Parameter         | Type    | Description                                                         |
|-------------------|---------|---------------------------------------------------------------------|
| `vin`             | text    | Vehicle Identification Number. Required.                            |
| `refreshInterval` | integer | Polling interval in minutes. Default `15`.                          |
| `sPin`            | text    | Vehicle security PIN, only required to start auxiliary heating.     |
| `chargingProfile` | text    | Charging profile shown in the `chargingProfile` group, by name or id. Empty (default): the profile of the location the vehicle is currently at. |

## Channels

Channels that can be changed:

- `charging#charging-switch`, `climate#air-conditioning-switch`,
  `auxiliaryHeating#auxiliary-heating-switch` and `activeVentilation#active-ventilation-switch`
  start or stop the respective function.
- `charging#target-state-of-charge` and `charging#preferred-charge-mode` change the vehicle's
  charging settings immediately (one request each).
- The settings in the `chargingProfile` group change the shown charging profile immediately (two
  requests each, see below).
- The start parameters described below are only sent together with a start command.

All other channels are read-only.

### Unsupported Data and Operations

The binding adapts the `vehicle` thing to what the vehicle supports after the first poll:

- a **channel group** is **removed** when the vehicle does not support its data, e.g. `fuel` for a
  battery-electric vehicle, `charging` and `chargingProfile` for a vehicle without a high-voltage
  battery, or `auxiliaryHeating` for a vehicle without auxiliary heating. The API says so with an
  `*_UNSUPPORTED` error, or by never reporting the data. A group whose data the vehicle reported
  before, or that the API reports as disabled or unavailable, is kept while the data is missing;
- a start/stop switch (`charging-switch`, `air-conditioning-switch`, `auxiliary-heating-switch`,
  `active-ventilation-switch`) is **removed** from the thing when the vehicle supports neither
  starting nor stopping, e.g. the auxiliary heating switch of a vehicle without auxiliary heating;
- a channel that also shows a value (charging limit, charge mode, maximum charge current, charging
  profile settings, start parameters) stays, but becomes **read-only**. This also applies to the auxiliary heating's
  `start-mode` and `auxiliary-target-temperature` when the vehicle cannot choose the start mode or
  set the target temperature of its auxiliary heating; they are then no longer sent with the
  start command;
- the **maximum charge current** has two channels, of which a vehicle accepts **one**:
  `max-charge-current` (`REDUCED` or `MAXIMUM`) or `max-charge-current-ampere` (a limit in ampere).
  The other one is read-only. While the API cannot tell which one the vehicle accepts, the last
  known choice is kept; without one, both are read-only. Both are also read-only on vehicles whose
  charge current cannot be changed.

Commands for an operation the vehicle does not support are ignored with a warning in the log
instead of being sent. If the vehicle later reports data or an operation as supported, the
channels are added back or become writable again. When the API cannot determine the supported
operations, the switches and settings stay as they are.

### Start Parameters

Some settings are not changed on their own but sent along with a start command: the target
temperature and "without external power" for the air conditioning, and the duration, start mode
and target temperature for the auxiliary heating. Changing one of these channels costs no API
request; the value is kept until the next start command sends it, even if a poll in between
still reports the vehicle's previous value.

### Status (`status`)

| Channel                | Type     | Description                                                                         |
|------------------------|----------|-------------------------------------------------------------------------------------|
| `overall-doors-locked` | String   | Overall doors/trunk lock state: `YES`, `NO`, `OPENED`, `TRUNK_OPENED` or `UNKNOWN`. |
| `locked`               | Switch   | Whether the vehicle is locked (read-only).                                          |
| `reliable-lock-status` | String   | `LOCKED`, `UNLOCKED` or `UNKNOWN`. Only reported by newer vehicles.                 |
| `doors`                | Contact  | `OPEN` if any door is open.                                                         |
| `windows`              | Contact  | `OPEN` if any side window is open.                                                  |
| `lights`               | Switch   | `ON` if any light is on (read-only).                                                |
| `sunroof`              | Contact  | Sunroof state.                                                                      |
| `trunk`                | Contact  | Trunk state.                                                                        |
| `bonnet`               | Contact  | Bonnet state.                                                                       |
| `last-updated`         | DateTime | When the vehicle last reported its status.                                          |

The Contact and Switch channels are `UNDEF` when the vehicle reports the status as unknown, or as
unsupported (e.g. the sunroof of a vehicle without one). Škoda may add further values over time;
these are `UNDEF` as well, and the DEBUG log shows the value. To use these channels with other item
types, see the [FAQ](#how-do-i-use-the-doors-or-lights-with-another-item-type).

### Odometer (`odometer`)

| Channel | Type | Description |
|---------|------|--------------|
| `mileage` | Number:Length | Total distance travelled. |
| `last-updated` | DateTime | When the odometer was last reported. |

### Fuel & Range (`fuel`)

Only reported for vehicles with a combustion engine, including hybrids.

| Channel | Type | Description |
|---------|------|--------------|
| `car-type` | String | Drivetrain type. |
| `adblue-range` | Number:Length | AdBlue range (diesel only). |
| `total-range` | Number:Length | Total range. |
| `primary-engine-type` / `secondary-engine-type` | String | Engine type (secondary is populated for plug-in hybrids). |
| `primary-state-of-charge` / `secondary-state-of-charge` | Number:Dimensionless | Engine state of charge. |
| `primary-fuel-level` / `secondary-fuel-level` | Number:Dimensionless | Engine fuel level. |
| `primary-range` / `secondary-range` | Number:Length | Engine range. |
| `last-updated` | DateTime | When fuel status was last reported. |

### Position (`position`)

| Channel | Type | Description |
|---------|------|--------------|
| `parking-state` | String | `PARKED` or `IN_MOTION`. |
| `location` | Location | GPS coordinates (only when parked). |
| `address` | String | Formatted address (only when parked). |

### Charging (`charging`)

Only reported for battery-electric and plug-in hybrid vehicles.

| Channel                                                              | Type                 | Description                                                                                                                                                                                                                                                               |
|----------------------------------------------------------------------|----------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `state-of-charge`                                                    | Number:Dimensionless | Battery state of charge.                                                                                                                                                                                                                                                  |
| `remaining-range`                                                    | Number:Length        | Remaining electric range.                                                                                                                                                                                                                                                 |
| `charging-state`                                                     | String               | Charging state, e.g. `CHARGING`, `READY_FOR_CHARGING` or `CHARGING_ERROR`. `UNDEF` when the vehicle reports a combination that has no name (e.g. cable plugged in and unlocked while not charging) - use `plug-connection-state` to tell whether the cable is plugged in. |
| `charging-error-reason`                                              | String               | Cause of a charging error as reported by the vehicle, e.g. `NO_GRID_VOLTAGE`, `ERROR_LOCK` or `ERROR_CHARGING_SYSTEM`. Only set while `charging-state` is `CHARGING_ERROR`, `UNDEF` otherwise.                                                                            |
| `charge-type`                                                        | String               | `AC`, `DC` or `OFF`.                                                                                                                                                                                                                                                      |
| `plug-connection-state`                                              | String               | `CONNECTED` or `DISCONNECTED`.                                                                                                                                                                                                                                            |
| `plug-lock-state`                                                    | String               | `LOCKED` or `UNLOCKED`.                                                                                                                                                                                                                                                   |
| `charge-power`                                                       | Number:Power         | Current charge power.                                                                                                                                                                                                                                                     |
| `charge-rate`                                                        | Number:Speed         | Charge rate in distance/hour.                                                                                                                                                                                                                                             |
| `remaining-time`                                                     | Number:Time          | Remaining time to fully charged.                                                                                                                                                                                                                                          |
| `fully-charged-at`                                                   | DateTime             | Estimated time fully charged.                                                                                                                                                                                                                                             |
| `target-state-of-charge`                                             | Number:Dimensionless | Charging limit. Vehicles typically accept 50 to 100 % in steps of 10.                                                                                                                                                                                                     |
| `preferred-charge-mode`                                              | String               | Charge mode, e.g. `MANUAL` or `TIMER`. Only the modes the vehicle reports as available are offered.                                                                                                                                                                       |
| `max-charge-current`                                                 | String               | Maximum AC charge current, `REDUCED` or `MAXIMUM`. Only writable if the vehicle accepts these values, see [Unsupported Data and Operations](#unsupported-data-and-operations).                                                                                            |
| `max-charge-current-ampere`                                          | Number               | Maximum AC charge current in ampere: 5, 10, 13 or 32. Only writable if the vehicle accepts a limit in ampere.                                                                                                                                                             |
| `battery-care-mode-target`, `charging-care-mode`, `auto-unlock-plug` | various              | Read-only charging settings - not changeable through this API.                                                                                                                                                                                                            |
| `charging-switch`                                                    | Switch               | Start/stop charging.                                                                                                                                                                                                                                                      |
| `last-updated`                                                       | DateTime             | When charging status was last reported.                                                                                                                                                                                                                                   |

### Climate (`climate`)

| Channel | Type | Description |
|---------|------|--------------|
| `climate-state` | String | Air conditioning state. |
| `target-temperature` | Number:Temperature | Target cabin temperature, sent with the next air conditioning start. |
| `estimated-reach-target-temperature-at` | DateTime | Estimated time the target temperature is reached. |
| `without-external-power` | Switch | Whether the air conditioning may run without external power, sent with the next air conditioning start. |
| `at-unlock` | Switch | Whether the air conditioning starts when the vehicle is unlocked (read-only). |
| `window-heating-enabled`, `window-heating-front`, `window-heating-rear` | various | Window heating state (read-only). The front and rear channels were both labelled "Window Heating" before the 2026-12-01 version. |
| `air-conditioning-switch` | Switch | Start/stop the air conditioning using `target-temperature`. |
| `last-updated` | DateTime | When climate status was last reported. |

### Auxiliary Heating (`auxiliaryHeating`)

| Channel | Type | Description |
|---------|------|--------------|
| `auxiliary-heating-state` | String | Auxiliary heating state. |
| `start-mode` | String | `HEATING` or `VENTILATION`, sent with the next auxiliary heating start. Read-only if the vehicle cannot choose the start mode. |
| `duration` | Number:Time | Duration to run for, sent with the next auxiliary heating start. |
| `auxiliary-target-temperature` | Number:Temperature | Target cabin temperature, sent with the next auxiliary heating start. Read-only if the vehicle cannot set the target temperature of its auxiliary heating. |
| `auxiliary-estimated-reach-target-at` | DateTime | Estimated time the target temperature is reached. |
| `auxiliary-heating-switch` | Switch | Start/stop auxiliary heating. Requires `sPin` to be configured on the vehicle thing. |

### Active Ventilation (`activeVentilation`)

| Channel | Type | Description |
|---------|------|--------------|
| `active-ventilation-state` | String | Active ventilation state. |
| `active-ventilation-duration` | Number:Time | Duration it runs for when started (read-only - the API does not accept a duration for active ventilation). |
| `active-ventilation-switch` | Switch | Start/stop active ventilation. |

### Charging Profile (`chargingProfile`)

Charging profiles are the saved charging locations set up in the MyŠkoda app. The group shows
**one** profile: by default the profile of the location the vehicle is currently at, or the
profile set with the `chargingProfile` configuration parameter (useful to change e.g. the "Home"
profile while the vehicle is away). When the vehicle is not at a saved location and no profile is
configured, the channels are `UNDEF` and changes are rejected with a warning in the log.

| Channel | Type | Description |
|---------|------|--------------|
| `name` | String | Name of the profile. |
| `at-location` | Switch | Whether the vehicle is at the location of this profile. |
| `next-charging-time` | String | Next time (`HH:mm`, vehicle local time) charging is triggered by this profile; only while the vehicle is at its location. |
| `target-state-of-charge` | Number:Dimensionless | Target state of charge of this profile. |
| `max-charge-current` | String | `REDUCED` or `MAXIMUM`. |
| `auto-unlock-plug` | String | `PERMANENT` or `OFF`. |
| `min-state-of-charge-enabled` | Switch | Charge immediately, regardless of timers, while the battery is below `min-state-of-charge`. |
| `min-state-of-charge` | Number:Dimensionless | Battery level for immediate charging. |
| `timers` | String | Timers as text, e.g. `1: 07:00 Mon, Fri; 2: 06:30 once Tue (off)` (read-only). |
| `preferred-charging-times` | String | Preferred charging times as text, e.g. `1: 22:00-06:00` (read-only). |
| `last-updated` | DateTime | When the charging profiles were last reported. |

The API only accepts a charging profile as a whole. When one of these settings is changed, the
binding first reads the profile again - so changes made in the MyŠkoda app since the last poll
are kept - and then sends it back complete, with just that setting changed. Timers and preferred
charging times are sent back unchanged. A change therefore costs **two** requests.

The vehicle applies a profile change with some delay, so for a while the API still reports the
previous value. The binding remembers its own changes and keeps showing (and sending) them until
the vehicle reports them, for at most 10 minutes - so several settings can be changed one after
another without one change undoing the previous one.

`charging#target-state-of-charge` and `chargingProfile#target-state-of-charge` are different
settings: the first is the vehicle's current charging limit, the second the limit stored in the
profile, which the vehicle applies when it arrives at that location.

## Full Example

### `myskoda.things`

```java
Bridge myskoda:account:home "MySkoda Account" [ apiKey="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" ] {
    Thing vehicle mycar "My Škoda" [ vin="TMBJJ9NX0N1234567", refreshInterval=15, chargingProfile="Home" ]
}
```

### `myskoda.items`

```java
Switch      MySkoda_Locked            "Locked"                { channel="myskoda:vehicle:home:mycar:status#locked" }
Contact     MySkoda_Doors             "Doors"                 { channel="myskoda:vehicle:home:mycar:status#doors" }
Number:Length MySkoda_Mileage         "Mileage [%.0f %unit%]" { channel="myskoda:vehicle:home:mycar:odometer#mileage" }
Number:Dimensionless MySkoda_SoC      "State of Charge [%.0f %%]" { channel="myskoda:vehicle:home:mycar:charging#state-of-charge" }
Number:Dimensionless MySkoda_Limit    "Charging Limit [%.0f %%]" { channel="myskoda:vehicle:home:mycar:charging#target-state-of-charge" }
Number:Dimensionless MySkoda_HomeLimit "Home Charging Limit [%.0f %%]" { channel="myskoda:vehicle:home:mycar:chargingProfile#target-state-of-charge" }
Switch      MySkoda_Charging          "Charging"              { channel="myskoda:vehicle:home:mycar:charging#charging-switch" }
Number:Temperature MySkoda_TargetTemp "Target Temperature [%.1f %unit%]" { channel="myskoda:vehicle:home:mycar:climate#target-temperature" }
Switch      MySkoda_AirConditioning   "Air Conditioning"      { channel="myskoda:vehicle:home:mycar:climate#air-conditioning-switch" }
Location    MySkoda_Location          "Location"              { channel="myskoda:vehicle:home:mycar:position#location" }
```

## Troubleshooting

| Symptom                                                        | Cause and fix                                                                                                                                              |
|----------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Vehicle `OFFLINE`, "Authentication challenge without WWW-Authenticate header" (versions before 2026-10-14) | The API rejected the API key - it is invalid or expired. Create a new key in the app; update the binding to get a clear error message. |
| Bridge `OFFLINE`, "API key has expired"                        | Create a new key in the MyŠkoda app and update the bridge's `apiKey`.                                                                                     |
| Bridge `OFFLINE`, "API rejected the API key"                   | The key was revoked or is invalid. Create a new key in the MyŠkoda app and update the bridge's `apiKey`; the vehicles poll again right away. |
| A percentage shows e.g. `0.8` or `1` instead of `80 %`         | The item uses the unit `ONE`. Give it the unit `%` (item metadata `unit`, or a label pattern such as `[%.0f %%]` in `.items` files). |
| Vehicle `OFFLINE` with a configuration error after the first poll | The key does not cover this VIN (or is invalid). Check the VIN, or create a key that includes the vehicle.                                                |
| Vehicle `OFFLINE`, rate limit message                          | The vehicle's hourly quota is used up. It comes back online by itself; increase `refreshInterval` or send fewer commands.                                    |
| A command has no effect, warning in the log                    | The vehicle refused the operation (not supported, currently disabled, not authorized for your user, or temporarily not accepting requests). The log shows the reason. |
| A channel group or switch disappeared, or a setting cannot be changed any more | The vehicle does not support that data or operation, see [Unsupported Data and Operations](#unsupported-data-and-operations). |
| `chargingProfile` channels are `UNDEF`, changes are rejected | The vehicle is not at a saved charging location, or no profile matches the `chargingProfile` parameter. Set the parameter to the profile's name as shown in the app (or its id). |
| `target-state-of-charge` is rejected                           | Most vehicles only accept 50 to 100 % in steps of 10; the log lists the values the vehicle accepts.                                                        |

## FAQ

### The charging limit shows only a value, without a control

The Main UI chooses the default widget of an item from its type and semantic tags. A `Setpoint`
only gets a control automatically for some combinations: a plain `Number` item (input field),
`Number:Temperature` or the property `Temperature` (stepper), and the properties `Level`,
`ColorTemperature` or `SoundVolume` (slider). The charge limits (`charging#target-state-of-charge`,
`chargingProfile#target-state-of-charge` and `chargingProfile#min-state-of-charge`) are therefore
tagged `Setpoint` + `Level` and are shown as a slider.

Items created before the 2026-12-01 version are tagged `Setpoint` + `Energy` and keep these tags,
because openHAB never changes the tags of an item that already has a semantic class (see the next
question). Either change the property of the item from `Energy` to `Level` in its semantic class
settings, or set the widget yourself. In the item's **Add Metadata → Default Standalone Widget**,
enter:

```yaml
value: oh-stepper-card
config:
  min: 50
  max: 100
  step: 10
  buttonsOnly: false
```

Use `oh-stepper-item` (or `oh-slider-item`) in **Default List Item Widget** for the item's row in
the location and equipment cards.

### An item does not get the new semantic tags of its channel

openHAB copies a channel's tags to an item when the item is linked, but only if the item has no
semantic class (`Point`) yet, and it never updates them afterwards. When a new binding version
changes the tags of a channel, items that already have a class keep their old tags: change the
semantic class in the item settings, or remove its semantic tags and restart openHAB, which then
adds the channel's current tags. Unlinking and linking the item again does not help, because
removing a link only removes the channel's _current_ tags.

### How do I use the doors or lights with another item type?

The binding uses Contact for everything that is open or closed and Switch for the lock and the
lights, so the items work without conversion in the UI, in groups (e.g. `Group:Contact:OR(OPEN,CLOSED)`)
and in rules. String is only used for `overall-doors-locked` and `reliable-lock-status`, which
have more values or repeat another channel.

If you need another item type, convert the value with the `MAP` profile. Install the Map
Transformation add-on and set the profile on the link:

```java
// Switch that is ON while a door is open
Switch MySkoda_DoorsOpen   "Doors Open"      { channel="myskoda:vehicle:home:mycar:status#doors" [ profile="transform:MAP", function="|OPEN=ON;CLOSED=OFF" ] }
// text of your choice
String MySkoda_WindowsText "Windows [%s]"    { channel="myskoda:vehicle:home:mycar:status#windows" [ profile="transform:MAP", function="|OPEN=open;CLOSED=closed;UNDEF=unknown" ] }
String MySkoda_LightsText  "Lights [%s]"     { channel="myskoda:vehicle:home:mycar:status#lights" [ profile="transform:MAP", function="|ON=on;OFF=off;UNDEF=unknown" ] }
// Contact from a String channel: any door, the bonnet or the trunk is open
Contact MySkoda_AnyOpen    "Vehicle Open"    { channel="myskoda:vehicle:home:mycar:status#overall-doors-locked" [ profile="transform:MAP", function="|YES=CLOSED;NO=CLOSED;OPENED=OPEN;TRUNK_OPENED=OPEN;UNKNOWN=UNDEF" ] }
```

For items managed in the Main UI, select the profile `MAP` on the link and enter the same function.

### Is a setting read-only on purpose?

Check the item in the REST API (Developer Tools → API Explorer, `GET /rest/items/{itemName}`).
`stateDescription.readOnly` is `true` when the binding made the channel read-only because the
vehicle does not support changing it (see [Unsupported Data and Operations](#unsupported-data-and-operations)).
If it is `false`, the binding accepts commands and only the widget is missing (see above).

### When did the vehicle last report its data?

Each channel group has a `last-updated` channel with the time the **vehicle** last reported that
part, e.g. `status#last-updated`. These channels are advanced, so tick "Show advanced" in the
thing's channel list to see them. They show when the vehicle sent the data, usually when it was
parked or locked, not when the binding last polled - while the vehicle sleeps, they can be hours
or days old.

## Upgrading

The binding has not been released as part of openHAB yet, so there are no version numbers; the
dates below refer to the entries in the [changelog](#changelog).

### From the 2026-12-01 Version

- **The item types of six status channels changed**: `doors`, `windows`, `sunroof`, `trunk` and
  `bonnet` are now Contact, `lights` is now Switch. Existing `vehicle` things are converted on the
  first start after the update, but String items linked to these channels are no longer updated.
  Create the items again as Contact or Switch, or keep String items and convert the value with a
  profile (see [FAQ](#how-do-i-use-the-doors-or-lights-with-another-item-type)). Rules must compare
  with the states `OPEN`, `CLOSED`, `ON` and `OFF` instead of texts, and with `UNDEF` instead of
  `UNKNOWN` and `UNSUPPORTED`.
- `charging#max-charge-current` or `charging#max-charge-current-ampere` becomes writable, depending
  on which one your vehicle accepts. Existing `vehicle` things get the semantic tags of the two
  channels on the first start after the update; items that already have a semantic class keep it
  (see [FAQ](#an-item-does-not-get-the-new-semantic-tags-of-its-channel)).

### From openHAB 5.2 to 5.3

openHAB 5.3 replaced the HTTP client library (Jetty 9) that the binding uses by an incompatible
version (Jetty 12), so each openHAB version needs its own build of the binding: a build for 5.2
does not start on 5.3 and vice versa. Remove the old JAR from the `addons` folder and install the
one built for 5.3. Things, items and links are kept, no other change is needed.

### From the 2026-10-14 Version

- The new `charging#charging-error-reason` channel is added to existing `vehicle` things
  automatically on the first start after the update.
- The auxiliary heating's `start-mode` and `auxiliary-target-temperature` become read-only if
  your vehicle does not support them. Before, the binding always sent them, which the API now
  rejects for such vehicles - so the auxiliary heating did not start at all.
- **Semantic tags of writable channels are repaired and completed.** The channel refresh of the
  2026-09-26 version removed all tags from the channels it refreshed (`target-state-of-charge`,
  `preferred-charge-mode`, `target-temperature`, `without-external-power`, `start-mode`,
  `duration`, `auxiliary-target-temperature`) instead of updating them, and several writable
  charging profile settings never had tags. Existing `vehicle` things get the tags on the first
  start after the update. Items linked to these channels that have no semantic class yet get the
  new tags after the next restart of openHAB; items that already have one keep it (see
  [FAQ](#an-item-does-not-get-the-new-semantic-tags-of-its-channel)).
- The charge limits are now tagged `Setpoint` + `Level` instead of `Setpoint` + `Energy`, so the
  Main UI shows a slider (see [FAQ](#the-charging-limit-shows-only-a-value-without-a-control)).
- **Percentages:** `Number:Dimensionless` items without a `unit` (e.g. defined in `.items` files with
  `%unit%` in the label) used the unit `ONE`, so 80 % was 0.8 and a command of 80 meant 8000 %.
  Such items now use `%`. If rules compared these items with fractions such as `0.8`, compare with
  `80 %` instead.
- A revoked or invalid API key now takes the account bridge offline, like an expired one; the
  bridge comes back online with the next successful request.

### From the 2026-09-26 Version

With the 2026-09-26 version, a `vehicle` thing created with that version could not be
initialized: it stayed `UNINITIALIZED`, and the log showed `Could not inform the ThingTracker`
when adding it, or `IllegalArgumentException: Duplicate channels
myskoda:vehicle:...:charging#plug-connection-state` after a restart. Updating the binding does
not repair such a thing, because it was stored without the information that it is already up
to date. **Delete the affected `vehicle` thing and add it again** after updating; item links
are kept if you use the same thing id. Things created with the 2026-08-31 version and upgraded
are not affected.

### From the 2026-08-31 Version

- **New channels are added automatically.** Existing `vehicle` things created in the UI get the
  new `charging#plug-connection-state` and `charging#plug-lock-state` channels and the
  `chargingProfile` group on the first start after the upgrade (through the binding's thing type
  update instructions). Things defined in
  `.things` files always use the current channel list anyway. Only if the channels are still
  missing, delete and re-add the `vehicle` thing.
- **New channel group `chargingProfile`** - also added automatically, like the plug channels.
- **Unsupported groups and controls are removed:** after the first poll, the channel groups of
  data and the start/stop switches of operations your vehicle does not support are removed from
  the thing (see [Unsupported Data and Operations](#unsupported-data-and-operations)). Items
  linked to such a channel keep an orphaned link that you can delete; they never received data
  for that vehicle anyway.
- **Channels that became writable** (`target-state-of-charge`, `preferred-charge-mode`,
  `without-external-power`, `start-mode`) are refreshed automatically. Their new semantic tags
  were lost in this refresh and are only restored by the 2026-12-01 version (e.g. `target-state-of-charge` is now a `Setpoint`). **Items you already linked
  to them keep their old semantic tags**, though - openHAB copies the tags when an item is created
  and never updates them. The Main UI decides by these tags whether it shows a control or just the
  value, so change the semantic class of such items to `Setpoint` (charging limit) or `Control`
  (charge mode) in the item settings, or delete and re-create them. Check your rules: a
  `sendCommand` to `target-state-of-charge` or `preferred-charge-mode` now **changes the
  vehicle's settings** and costs a request; use `postUpdate` if you only meant to change the
  item state.
- **Air conditioning without external power:** Until now the binding always started the air
  conditioning with "without external power" enabled. It now uses the vehicle's own setting (or
  the value set on `climate#without-external-power`). If that setting is off in your vehicle, the
  air conditioning no longer starts when the vehicle is not plugged in - switch the channel `ON`
  to get the old behavior.
- **Auxiliary heating start mode:** The auxiliary heating used to always start in `HEATING` mode.
  It now uses the mode reported by the vehicle (or the value set on `auxiliaryHeating#start-mode`).
- **Rate limit per vehicle:** The quota is now tracked per VIN instead of per API key. If you had
  increased `refreshInterval` because several vehicles share one key, you can lower it again.
- The new, optional `chargingProfile` parameter needs no action; no configuration parameters were
  renamed or removed.

## Changelog

### 2026-12-24

- Support openHAB 5.3 (Jetty 12).
- Support version 1.3.0 of the API contract.
- The maximum charge current can be changed: `max-charge-current` or `max-charge-current-ampere` is
  writable, depending on which one the vehicle accepts according to its `setChargingCurrent`
  operation.
- The status channels `doors`, `windows`, `sunroof`, `trunk` and `bonnet` are Contact and `lights` is
  Switch instead of String, like `locked` already was. Unknown, unsupported and new values are `UNDEF`.
- The auxiliary heating needs the S-PIN only as long as the API reports `requiresSpin` for it (which
  it currently does for all vehicles).
- Fix: a channel group of which only some channels existed was never completed, e.g. after an update
  added channels to a group that was removed from the thing at that time.

### 2026-12-01

- Support version 1.2.0 of the API contract.
- Fix: the auxiliary heating could not be started on vehicles that cannot choose its start mode
  or set its target temperature. Since API 1.2.0 such a request is rejected with
  `operation-not-supported`. The binding now reads the `vehicleDependentParameters` of the
  `startAuxiliaryHeating` operation, sends `startMode` and `targetTemperature` only when the
  vehicle lists them, and makes the `start-mode` and `auxiliary-target-temperature` channels
  read-only otherwise.
- New charging state `CHARGING_ERROR` and new channel `charging-error-reason` with its cause.
- Writable channels get semantic tags: `Control` for the charging profile's maximum charge current,
  plug auto-unlock and minimum state of charge switch, "without external power" and the auxiliary
  heating start mode, `Setpoint` for the minimum state of charge and the auxiliary heating
  duration. The charge limits are tagged `Setpoint` + `Level` instead of `Setpoint` + `Energy`, so
  the Main UI shows a slider for them.
- Fix: the channel refresh of the 2026-09-26 version removed the semantic tags of the channels it
  refreshed on existing things; they are restored.
- The front and rear window heating channels are labelled "Front Window Heating" and "Rear Window
  Heating" instead of both "Window Heating".
- New FAQ section in the README.
- Fix: a field the API sent as `null` could stop the polling of a vehicle for good, leaving the
  thing online with frozen values. Such fields now keep their defaults, and an unexpected error
  only fails the current poll.
- Fix: percent channels used the unit `ONE` for items without a unit, showing 80 % as 0.8 and
  turning a command of 80 into 8000 %. They now declare `%`.
- A revoked or invalid API key takes the account bridge offline, not only an expired one. A
  successful request brings the bridge back online, and vehicles held offline by the bridge poll
  right away once it is online again instead of waiting for their next poll.
- Changing the bridge configuration keeps the rate limits of the vehicles, so a running
  `429 Too Many Requests` block is still honored.
- A channel group is only removed when the API reports its data as unsupported, or never
  reported it. Before, any other error or a single missing part removed the group until the next
  poll, setting its items to `NULL` in between.
- Read-only changes are announced to the UI, and the read-only flags and options of a removed
  thing are forgotten. A channel structure change that could not be applied is applied on the
  next poll.
- `overall-doors-locked` and `mileage` are `UNDEF` instead of empty or `0 km` when the vehicle does
  not report them.

### 2026-10-14

- Fix: a rejected API key was reported as `COMMUNICATION_ERROR` "HTTP protocol violation:
  Authentication challenge without WWW-Authenticate header" instead of as an invalid or expired
  key. The binding now uses its own HTTP client that passes such responses through.

### 2026-10-13

- Fix: newly created `vehicle` things got stuck in `UNINITIALIZED` with "Duplicate channels"
  errors. The thing type did not declare its `thingTypeVersion`, so openHAB applied all update
  instructions to new things, re-adding channels they already had.

### 2026-09-26

- Set the charging limit (`target-state-of-charge`) and the charge mode (`preferred-charge-mode`),
  using the new API endpoints `PUT /charging/limit` and `PUT /charging/mode`. The charge mode
  options are limited to the modes the vehicle reports as available.
- `without-external-power` (air conditioning) and `start-mode` (auxiliary heating) can be set and
  are sent with the next start command instead of fixed values.
- Start parameters (target temperatures, duration, start mode, without external power) set
  through a channel are no longer overwritten by a poll before they are sent.
- Existing channels that became writable are refreshed through update instructions, so they get
  their new semantic tags and descriptions.
- New `chargingProfile` channel group to view and change the settings of a charging profile
  (target state of charge, max charge current, plug auto-unlock, minimum state of charge), using
  `PUT /charging-profiles/{id}`, and new `chargingProfile` configuration parameter to select
  the profile. The profile is read again before each change, and changes the vehicle has not
  reported yet are kept so consecutive changes do not undo each other. Timers and preferred
  charging times are shown as read-only text.
- Channel groups of data the vehicle does not support (e.g. `fuel` for a battery-electric
  vehicle) and controls of operations it does not support are removed, and settings it cannot
  change become read-only; commands for them are no longer sent.
- New channels `plug-connection-state` and `plug-lock-state` (API 1.1.0), and new `vehicle`
  properties `vehicleName` and `licensePlate`.
- The quota is tracked per VIN, as documented by the API, instead of per API key.
- A vehicle refusing an operation (`operation-not-authorized`, `vehicle-not-accepting-requests`)
  is no longer mistaken for an invalid API key or an exhausted quota.
- The retry time after `429 Too Many Requests` is taken from the `Retry-After` header.
- Error messages for rejected values list the values the API accepts.
- Documentation: API key instructions follow the official developer documentation, new sections
  on rate limits, troubleshooting and upgrading.

### 2026-08-31

- Initial version: `account` bridge and `vehicle` thing with status, odometer, fuel & range,
  position, charging, climate, auxiliary heating and active ventilation, plus start/stop of
  charging, air conditioning, auxiliary heating and active ventilation.
