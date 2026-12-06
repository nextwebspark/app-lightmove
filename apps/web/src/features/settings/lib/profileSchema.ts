import { z } from "zod";
import { DATE_FORMATS, isOfferedTimeZone, TIME_FORMATS } from "../../../lib/datetime";
import { LANGUAGE_OPTIONS } from "./profileOptions";
import { settingsWording } from "../wording";

/**
 * Settings → Profile validation, mirroring `UpdateProfileRequest`; the selects are checked against the server's
 * rules so a stale tab fails here with the field named. An empty value is "the workspace's".
 */

const languageValues = LANGUAGE_OPTIONS.map((option) => option.value);

/** The server's rule (`ContactDetails`): digits, spaces and + ( ) - . only, a plus only first, six digits at least. */
function isPhoneNumber(value: string): boolean {
  return /^[0-9+().\- ]+$/.test(value) && !value.slice(1).includes("+") && value.replace(/\D/g, "").length >= 6;
}

const LINKEDIN_PROFILE = /^(https?:\/\/)?([a-z0-9-]+\.)*linkedin\.com\/in\/[^/?#\s]+/i;

/**
 * The rules for a profile whose own time zone is saved as `savedTimezone`: that zone passes as it is — one saved before
 * the fixed list, like `US/Pacific`, still saves unchanged, as the server lets it — and a new choice must be listed.
 */
export function profileSchemaFor(savedTimezone: string | null) {
  return z.object({
    fullName: z
      .string()
      .trim()
      .min(1, settingsWording.text("profileSchema.enterYourFullName"))
      .max(160, settingsWording.text("profileSchema.thatNameIsTooLong")),

    // Optional and free text. Trimmed, and an empty box means "no title" — the server stores null.
    title: z.string().trim().max(120, settingsWording.text("profileSchema.thatTitleIsTooLong")),

    timezone: z.string().refine((value) => value === "" || value === savedTimezone || isOfferedTimeZone(value), {
      message: settingsWording.text("profileSchema.pickATimezoneFromThe"),
    }),

    dateFormat: z.enum(["", ...DATE_FORMATS], { message: settingsWording.text("profileSchema.pickADateFormatFrom") }),

    timeFormat: z.enum(["", ...TIME_FORMATS], { message: settingsWording.text("profileSchema.pickATimeFormatFrom") }),

    locale: z.string().refine((value) => languageValues.includes(value), {
      message: settingsWording.text("profileSchema.pickALanguageFromThe"),
    }),

    // Both optional, shown in the email signature; an empty box clears them.
    phone: z
      .string()
      .trim()
      .max(40, settingsWording.text("profileSchema.thatPhoneNumberIsToo"))
      .refine((value) => value === "" || isPhoneNumber(value), {
        message: settingsWording.text("profileSchema.enterAPhoneNumber"),
      }),

    linkedinUrl: z
      .string()
      .trim()
      .max(255, settingsWording.text("profileSchema.thatAddressIsTooLong"))
      .refine((value) => value === "" || LINKEDIN_PROFILE.test(value), {
        message: settingsWording.text("profileSchema.enterYourLinkedinProfileAddress"),
      }),
  });
}

// Built where it is used, never at import: its messages are wording, read when the form draws.
export type ProfileValues = z.infer<ReturnType<typeof profileSchemaFor>>;
