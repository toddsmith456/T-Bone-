# Seasonal theme availability

All boundaries use the Android device's local calendar date and time zone.

- **Meadowmark:** available beginning January 1, 2027. Before then it is omitted from the theme picker and a previously saved Meadowmark selection resolves to the normal T-Bone theme. The configured allowlisted npub may use Meadowmark before the unlock date.
- **Christmas themes:** available from local midnight on October 31 through December 31 each year. They are suppressed beginning local midnight on January 1, then become available again on the following October 31. Existing Christmas choices and effect preferences are retained while hidden and restored in the next season.
- **Welcome prompts:** Christmas is introduced once per Halloween season. Meadowmark's New Year introduction is shown once per installation after the 2027 unlock; either prompt can be dismissed.

The app refreshes the local date at midnight and when Android reports a date, clock, or time-zone change. These are client-side visibility rules, not a security boundary: a person who manually changes the device clock or modifies the app can bypass them. A trusted-time/server check would be needed to prevent clock tampering.
