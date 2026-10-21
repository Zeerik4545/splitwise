package com.example.splitwise.ui.expense.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.expense.PanelMuted
import com.example.splitwise.ui.expense.PanelText
import com.example.splitwise.ui.expense.ShareStation
import com.example.splitwise.ui.expense.SignagePanel
import com.example.splitwise.ui.expense.TotalStation
import com.example.splitwise.ui.expense.money
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.ui.format.Formatters
import java.util.Locale

/** Review step: the human sentence, each share, the user's effect, and for an edit the before → after list + reason. */
@Composable
internal fun ComposerReview(
    draft: ComposerDraft,
    expense: Expense,
    people: ComposerPeople,
    locale: Locale,
    onReason: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val money = { m: Money -> Formatters.money(m, locale) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val context = people.contextName(draft.form).orEmpty()
        // The headline: one ink panel with the total, then the plain sentence that explains it.
        SignagePanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContextBadge(draft.form, people, size = 24)
                Text(context, style = MaterialTheme.typography.labelLarge, color = PanelMuted)
            }
            Spacer(Modifier.height(8.dp))
            Text(money(expense.total), style = MaterialTheme.typography.displaySmall.money(), color = PanelText)
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (expense.groupId != null) R.string.ecomp_sentence_group else R.string.ecomp_sentence_direct,
                    people.name(expense.paidById), money(expense.total), expense.title, context,
                    Formatters.shortDate(expense.timestamp, locale),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = PanelMuted,
            )
        }

        // The split as a short route: a station per share, the total at the end of the line.
        SectionLabel(stringResource(R.string.ecomp_shares_heading))
        val line = contextLine(expense.groupId)
        Column {
            expense.splits.forEachIndexed { index, split ->
                ShareStation(line, people.name(split.memberId), money(split.amount), first = index == 0)
            }
            TotalStation(line, stringResource(R.string.metro_exp_total), money(expense.total), first = expense.splits.isEmpty())
        }
        if (expense.splits.none { it.memberId == expense.paidById }) {
            Text(stringResource(R.string.ecomp_payer_not_in_split, people.name(expense.paidById)), style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val effect = userEffect(expense, people.currentUserId)
        Text(
            text = when (effect) {
                is UserEffect.Lent -> stringResource(R.string.ecomp_effect_lent, money(effect.amount))
                is UserEffect.Owes -> stringResource(R.string.ecomp_effect_owe, people.name(effect.payerId), money(effect.amount))
                UserEffect.None -> stringResource(R.string.ecomp_effect_none)
            },
            // The colour always rides with the words ("You lent", "You owe").
            color = when (effect) {
                is UserEffect.Lent -> OwedGreen
                is UserEffect.Owes -> OwesOrange
                UserEffect.None -> MaterialTheme.colorScheme.onSurface
            },
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures),
            modifier = Modifier.padding(vertical = 4.dp),
        )

        if (draft.editing) {
            draft.before(locale)?.let { before -> EditChanges(editDiff(before, expense), people, locale) }
            val reasonError = if (draft.saveAttempted && !draft.reasonValid) stringResource(R.string.ecomp_reason_error) else null
            OutlinedTextField(
                value = draft.reason,
                onValueChange = { if (it.length <= ExpensePolicy.MAX_REASON_LENGTH) onReason(it) },
                label = { Text(stringResource(R.string.ecomp_reason)) },
                isError = reasonError != null,
                supportingText = {
                    Text(reasonError ?: stringResource(R.string.ecomp_char_count, draft.reason.length, ExpensePolicy.MAX_REASON_LENGTH))
                },
                modifier = Modifier.fillMaxWidth().semantics { reasonError?.let { error(it) } },
            )
        }
        FieldError(draft.saveError)
    }
}

@Composable
private fun EditChanges(diff: EditDiff, people: ComposerPeople, locale: Locale) {
    SectionLabel(stringResource(R.string.ecomp_changes_heading))
    if (!diff.hasChanges) {
        Text(stringResource(R.string.ecomp_no_changes), style = MaterialTheme.typography.bodyMedium)
        return
    }
    @Composable
    fun change(label: Int, before: String, after: String) =
        ValueRow(stringResource(label), stringResource(R.string.ecomp_change_value, before, after))
    val money = { m: Money -> Formatters.money(m, locale) }
    diff.title?.let { change(R.string.ecomp_change_title, it.first, it.second) }
    diff.total?.let { change(R.string.ecomp_change_total, money(it.first), money(it.second)) }
    diff.payer?.let { change(R.string.ecomp_change_payer, people.name(it.first), people.name(it.second)) }
    diff.date?.let { change(R.string.ecomp_change_date, Formatters.shortDate(it.first, locale), Formatters.shortDate(it.second, locale)) }
    diff.category?.let { change(R.string.ecomp_change_category, it.first.displayName, it.second.displayName) }
    if (diff.notesChanged) Text(stringResource(R.string.ecomp_change_notes))
    diff.shares.forEach { share ->
        ValueRow(
            people.name(share.memberId),
            if (share.changed) stringResource(R.string.ecomp_change_value, money(share.before), money(share.after)) else money(share.after),
        )
    }
}

@Composable
private fun ValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TabularFigures), modifier = Modifier.padding(start = 8.dp))
    }
}

/** "Someone else changed this expense": review their version (keeps the reason) or discard. */
@Composable
internal fun ConflictDialog(
    conflict: ConflictSnapshot,
    people: ComposerPeople,
    locale: Locale,
    onReview: () -> Unit,
    onDiscard: () -> Unit,
) {
    val form = conflict.form
    val total = (form.total(locale) as? MoneyParseResult.Ok)?.money
    AlertDialog(
        onDismissRequest = {}, // a choice is required
        title = { Text(stringResource(R.string.ecomp_conflict_title)) },
        text = {
            Text(
                stringResource(
                    R.string.ecomp_conflict_body,
                    people.name(conflict.updatedBy), form.title, total?.let { Formatters.money(it, locale) } ?: form.amountText,
                    people.name(form.payerId),
                ),
            )
        },
        confirmButton = { TextButton(onClick = onReview) { Text(stringResource(R.string.ecomp_conflict_review)) } },
        dismissButton = { TextButton(onClick = onDiscard) { Text(stringResource(R.string.ecomp_conflict_discard)) } },
    )
}
