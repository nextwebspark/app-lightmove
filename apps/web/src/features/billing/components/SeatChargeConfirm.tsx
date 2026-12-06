import { formatAed, formatResetDate, type SeatCharge } from "../lib/billingView";
import { billingWording } from "../wording";

/** The confirm step before a staff invitation that will add a paid seat: what the card is charged, and when. */
export function SeatChargeConfirm({ email, roleLabel, charge }: { email: string; roleLabel: string; charge: SeatCharge }) {
  const billedYearly = charge.annual ? ", billed yearly" : "";
  return (
    <div className="text-[13px]/[1.55] text-u-text2">
      <p>
        <span className="font-medium text-u-text">{email}</span> joins as {roleLabel}. When they accept, your card is
        charged for one {charge.planName} seat:
      </p>
      <ul className="my-3 space-y-1 rounded-lg border border-u-border bg-u-sunken px-4 py-3 font-mono text-xs text-u-text">
        <li>
          {formatAed(charge.monthlyFils)} a month{billedYearly && `${billedYearly} (${formatAed(charge.monthlyFils * 12)})`},
          before VAT
        </li>
        {charge.nowFils !== null && charge.until && (
          <li>
            {billingWording.text("seatChargeConfirm.aboutAtOnceForThe", {
              aed: formatAed(charge.nowFils),
              resetDate: formatResetDate(charge.until),
            })}
          </li>
        )}
      </ul>
      <p>
        {charge.annual
          ? billingWording.text("seatChargeConfirm.thisSeatTakesYourBillYearly", {
            seatsAfter: charge.seatsAfter,
            aed: formatAed(charge.monthlyTotalFils),
          })
          : billingWording.text("seatChargeConfirm.thisSeatTakesYourBillMonthly", {
            seatsAfter: charge.seatsAfter,
            aed: formatAed(charge.monthlyTotalFils),
          })}
      </p>
    </div>
  );
}
