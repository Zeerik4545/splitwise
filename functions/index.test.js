import assert from "node:assert/strict";
import { test } from "node:test";
import { inviteMail } from "./index.js";

const invite = { email: "ali@example.com", groupId: "g1", groupName: "Team Office", inviterName: "Sara", status: "PENDING" };

test("mails a new invite and a re-invite, nothing else", () => {
  assert.equal(inviteMail(undefined, invite).to, "ali@example.com");
  assert.ok(inviteMail({ ...invite, status: "CANCELLED" }, invite));
  assert.equal(inviteMail(invite, { ...invite, status: "ACCEPTED" }), null);
  assert.equal(inviteMail(invite, invite), null);
  assert.equal(inviteMail(invite, undefined), null);
});

test("group and friend invites read differently", () => {
  assert.equal(inviteMail(undefined, invite).subject, "Sara invited you to Team Office on Splitwise");
  const friend = inviteMail(undefined, { ...invite, groupId: "", groupName: "" });
  assert.equal(friend.subject, "Sara wants to split expenses with you on Splitwise");
  assert.match(friend.text, /sign up with ali@example\.com/);
});
