import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { defineSecret } from "firebase-functions/params";
import * as logger from "firebase-functions/logger";
import nodemailer from "nodemailer";

initializeApp();

// Any SMTP account sends: by default a Gmail address with an app password. For Resend, Brevo or SendGrid
// (once there's a sending domain) put SMTP_HOST and MAIL_FROM in functions/.env.
const SMTP_USER = defineSecret("SMTP_USER");
const SMTP_PASSWORD = defineSecret("SMTP_PASSWORD");

const APP_URL = "https://splitwise-9d8c08.web.app";
const DAILY_LIMIT = 20; // invite emails per inviter per UTC day

/** The email for an invitation write, or null unless the write made it PENDING (a new invite or a re-invite). */
export function inviteMail(before, after) {
  if (after?.status !== "PENDING" || before?.status === "PENDING") return null;
  const who = after.inviterName;
  return {
    to: after.email,
    subject: after.groupId
      ? `${who} invited you to ${after.groupName} on Splitwise`
      : `${who} wants to split expenses with you on Splitwise`,
    text: [
      after.groupId
        ? `${who} added you to the group "${after.groupName}" on Splitwise, to share expenses and see who owes whom.`
        : `${who} wants to add you as a friend on Splitwise, to share expenses and see who owes whom.`,
      `Get the app and sign up with ${after.email}. The invitation will be waiting for you.`,
      APP_URL,
      "Not expecting this? You can ignore this email.",
    ].join("\n\n"),
  };
}

export const emailInvitation = onDocumentWritten(
  { document: "invitations/{id}", secrets: [SMTP_USER, SMTP_PASSWORD] },
  async (event) => {
    const after = event.data?.after.data();
    const mail = inviteMail(event.data?.before.data(), after);
    if (!mail) return;
    // Logs carry the inviter's UID only: invitation ids and bodies contain the invitee's email.
    const inviter = after.invitedBy;
    if (!(await isVerified(inviter)) || !(await withinDailyLimit(inviter))) {
      logger.warn("Invite email not sent: unverified inviter or daily limit", { inviter });
      return;
    }
    const user = SMTP_USER.value();
    const transport = nodemailer.createTransport({
      host: process.env.SMTP_HOST || "smtp.gmail.com",
      port: 587,
      requireTLS: true,
      auth: { user, pass: SMTP_PASSWORD.value() },
    });
    const info = await transport.sendMail({ from: `Splitwise <${process.env.MAIL_FROM || user}>`, ...mail });
    logger.info("Invite email sent", { inviter, messageId: info.messageId });
  },
);

/** Same test as the app: a verified email, or a Google account. Throwaway signups can't send mail. */
async function isVerified(uid) {
  const user = await getAuth().getUser(uid);
  return user.emailVerified || user.providerData.some((p) => p.providerId === "google.com");
}

/** Spam guard in mailQuota/{uid}, which only this function touches (the rules' catch-all denies clients). */
async function withinDailyLimit(uid) {
  const db = getFirestore();
  const ref = db.doc(`mailQuota/${uid}`);
  const day = new Date().toISOString().slice(0, 10);
  return db.runTransaction(async (tx) => {
    const quota = (await tx.get(ref)).data();
    const count = quota?.day === day ? quota.count : 0;
    if (count >= DAILY_LIMIT) return false;
    tx.set(ref, { day, count: count + 1 });
    return true;
  });
}
