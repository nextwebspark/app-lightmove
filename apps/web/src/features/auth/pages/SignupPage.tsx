import { zodResolver } from "@hookform/resolvers/zod";
import { useEffect, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { Button, Field, Input } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { EMAIL_FIELD_ERROR_CODES, fieldLabelOf, messageFor, type ApiErrorCode } from "../../../lib/errorCodes";
import { useAuth } from "../AuthProvider";
import { AUTH_LINK_CLASS, AuthShell, SubmitError, UNREACHABLE_MESSAGE } from "../components/AuthShell";
import { OAuthButtons } from "../components/OAuthButtons";
import { LegalConsent } from "../components/LegalConsent";
import { SIGNUP_STEPS, Stepper } from "../components/Stepper";
import { signupSchema, type SignupValues } from "../schemas";
import { clearSignupRestart, signupRestartName } from "../signupRestart";
import { signInWording } from "../wording";

const SIGNUP_INPUTS: readonly (keyof SignupValues)[] = [
  "fullName",
  "email",
  "password",
  "confirmPassword",
  "termsAccepted",
];

/**
 * Signup step 1 — "Create your account". Steps are routes, not local state: step 1 creates a real account, so a user who
 * closes the tab can sign back in and land where they left off.
 */
export function SignupPage() {
  const { signUp } = useAuth();
  const navigate = useNavigate();
  const [carriedFullName] = useState(signupRestartName);
  useEffect(clearSignupRestart, []);
  const [formError, setFormError] = useState<string | null>(null);
  // The address that turned out to already have an account — the one state with a real way forward
  // (log in), so it gets a CTA rather than a dead-end field error.
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null);

  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<SignupValues>({
    resolver: zodResolver(signupSchema),
    defaultValues: {
      fullName: carriedFullName,
      email: "",
      password: "",
      confirmPassword: "",
      termsAccepted: false,
    },
  });

  const onSubmit = async (values: SignupValues) => {
    setFormError(null);
    setRegisteredEmail(null);
    try {
      await signUp(values.fullName, values.email, values.password, values.termsAccepted);
      navigate("/signup/verify-email", { replace: true });
    } catch (error) {
      if (!(error instanceof ApiRequestError)) {
        setFormError(UNREACHABLE_MESSAGE);
        return;
      }

      if (EMAIL_FIELD_ERROR_CODES.includes(error.code as ApiErrorCode)) {
        setError("email", { message: messageFor(error) });
        // Already registered is the one email problem with a way forward: log in. The CTA carries the
        // typed address to prefill the login form — and deliberately nothing more. Which workspace the
        // account belongs to is never revealed pre-auth; that would be an enumeration oracle.
        if (error.code === "EMAIL_ALREADY_REGISTERED") {
          setRegisteredEmail(values.email);
        }
        return;
      }

      // Field-level messages the server produced (its rules are the ones that actually count).
      // Only fields with an input take an inline error: one set on any other renders nowhere,
      // and the form just sits there refusing to submit.
      const unattributed: string[] = [];
      for (const [field, message] of Object.entries(error.fieldErrors)) {
        if (SIGNUP_INPUTS.includes(field as keyof SignupValues)) {
          setError(field as keyof SignupValues, { message });
        } else {
          unattributed.push(`${fieldLabelOf(field)}: ${message}`);
        }
      }
      if (Object.keys(error.fieldErrors).length > 0 && unattributed.length === 0) return;

      setFormError(unattributed[0] ?? messageFor(error));
    }
  };

  return (
    <AuthShell
      wide
      languageSwitcher
      title="Create your account"
      subtitle={signInWording.text("signupPage.stepOneYourDetails")}
      above={<Stepper steps={SIGNUP_STEPS} current={1} />}
      accountPrompt={
        <>
          Already have an account?{" "}
          <Link to="/login" className={AUTH_LINK_CLASS}>
            Sign in
          </Link>
        </>
      }
    >
      {/* Signing up with a provider lands in exactly the same place this form does — an account
          with no workspace, on step 2 — because the callback routes on what is true of the user
          rather than on how they arrived. */}
      <OAuthButtons onError={setFormError} placement="above" />

      <form onSubmit={handleSubmit(onSubmit)} noValidate>
        <Field label="Full name" error={errors.fullName?.message}>
          <Input
            autoComplete="name"
            autoFocus={!carriedFullName}
            placeholder="Yara Haddad"
            invalid={!!errors.fullName}
            {...register("fullName")}
          />
        </Field>

        <Field
          label="Work email"
          error={errors.email?.message}
          hint={signInWording.text("signupPage.yourCompanyDomainNotA")}
        >
          <Input
            type="email"
            autoComplete="email"
            autoFocus={!!carriedFullName}
            placeholder="you@firm.com"
            invalid={!!errors.email}
            {...register("email")}
          />
        </Field>

        {registeredEmail && (
          <p className="-mt-2 mb-4 text-note text-u-text2">
            <Link
              to="/login"
              state={{ email: registeredEmail }}
              className="font-medium text-u-accent hover:underline"
            >
              Log in instead →
            </Link>
          </p>
        )}

        <Field
          label="Password"
          error={errors.password?.message}
          hint={signInWording.text("signupPage.useAtLeastEightCharacters")}
        >
          <Input
            type="password"
            autoComplete="new-password"
            placeholder="8+ characters"
            invalid={!!errors.password}
            {...register("password")}
          />
        </Field>

        <Field label="Confirm password" error={errors.confirmPassword?.message}>
          <Input
            type="password"
            autoComplete="new-password"
            placeholder="Re-enter your password"
            invalid={!!errors.confirmPassword}
            {...register("confirmPassword")}
          />
        </Field>

        <Controller
          control={control}
          name="termsAccepted"
          render={({ field, fieldState }) => (
            <LegalConsent checked={field.value} onChange={field.onChange} error={fieldState.error?.message} />
          )}
        />

        <Button type="submit" loading={isSubmitting} className="w-full">
          Continue
        </Button>
        <SubmitError message={formError} />
      </form>
    </AuthShell>
  );
}

