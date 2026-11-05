package com.example.splitwise.debug

import com.example.splitwise.data.FirestoreSplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.di.useFirebaseEmulators
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Debug only (Phase 3, docs/IOS_PORT.md): drives the shared Firebase layer against the local emulators and prints
 * `SMOKE` lines. iosApp calls it when launched with `-firebaseSmoke <email> <password>` (FirebaseSetup.swift):
 * sign in, sync the ledger, create a group with a guest and an expense, edit the expense (transaction), read its
 * revisions, sign out. Not part of the app's UI.
 */
fun runFirebaseSmoke(email: String, password: String) {
    MainScope().launch {
        fun say(line: String) = println("SMOKE $line")
        try {
            val auth = Firebase.auth
            val firestore = Firebase.firestore
            useFirebaseEmulators(auth, firestore)
            val repo = FirestoreSplitwiseRepository(auth, firestore)
            say("signIn: ${repo.signIn(email, password)}")
            val me = auth.currentUser?.uid ?: error("not signed in")
            say("sync: ${withTimeout(20_000) { repo.syncState.first { it !is SyncState.Loading } }}")
            say("loaded: ${repo.groups.value.size} groups ${repo.groups.value.map { it.name }}, ${repo.expenses.value.size} expenses, " +
                "${repo.members.value.size} members, ${repo.invitations.value.size} invitations, ${repo.groupEvents.value.size} events")

            val guest = Guest(Guest.ID_PREFIX + newId(), "Smoke guest")
            val group = repo.addGroup(Group(newId(), "iOS smoke", currency = Currencies.USD, memberIds = listOf(me), guests = listOf(guest)))
                .getOrThrow()
            val usd = { minor: Long -> Money(minor, Currencies.USD) }
            val expense = repo.addExpense(
                Expense(newId(), group.id, "Smoke dinner", usd(1_000), me, listOf(Split(me, usd(600)), Split(guest.id, usd(400))))
            ).getOrThrow()
            val synced = withTimeout(20_000) { repo.expenses.first { list -> list.any { it.id == expense.id } } }.first { it.id == expense.id }
            say("expense via listener: ${synced.title} ${synced.total.minorUnits} ${synced.splits.map { it.amount.minorUnits }} v${synced.version}")
            say("group via listener: ${withTimeout(20_000) { repo.groups.first { gs -> gs.any { it.id == group.id } } }.first { it.id == group.id }}")

            val edited = repo.updateExpense(synced.copy(title = "Smoke dinner (edited)"), expectedVersion = 1, reason = "smoke").getOrThrow()
            say("edited: ${edited.title} v${edited.version}")
            say("revisions: ${repo.loadRevisions(expense.id).getOrThrow().map { "${it.version} ${it.kind} '${it.before.title}' at=${it.editedAt}" }}")
            val events = withTimeout(20_000) { repo.groupEvents.first { es -> es.any { it.groupId == group.id } } }
            say("events: ${events.filter { it.groupId == group.id }.map { "${it.type} at=${it.createdAt}" }}")
            say("security: ${repo.securityInfo()}")
            repo.signOut()
            say("signedOut: ${repo.sessionState.value}")
            say("DONE")
        } catch (e: Throwable) {
            say("FAILED $e")
        }
    }
}
