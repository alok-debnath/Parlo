package io.github.alokdebnath.parlo.feature.contacts

import android.provider.ContactsContract.CommonDataKinds.Email as EmailKind
import android.provider.ContactsContract.CommonDataKinds.Event as EventKind
import android.provider.ContactsContract.CommonDataKinds.Phone as PhoneKind
import android.provider.ContactsContract.CommonDataKinds.Relation as RelationKind
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal as StructuredPostalKind
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import io.github.alokdebnath.parlo.core.model.LabeledValue

/** The kinds of labelled fields, with the types Android offers for each, in the order One UI lists them. */
internal enum class FieldKind(val types: List<Int>, val customType: Int) {
    Phone(
        listOf(
            PhoneKind.TYPE_MOBILE,
            PhoneKind.TYPE_HOME,
            PhoneKind.TYPE_WORK,
            PhoneKind.TYPE_MAIN,
            PhoneKind.TYPE_FAX_WORK,
            PhoneKind.TYPE_FAX_HOME,
            PhoneKind.TYPE_PAGER,
            PhoneKind.TYPE_OTHER,
        ),
        PhoneKind.TYPE_CUSTOM,
    ),
    Email(
        listOf(EmailKind.TYPE_HOME, EmailKind.TYPE_WORK, EmailKind.TYPE_MOBILE, EmailKind.TYPE_OTHER),
        EmailKind.TYPE_CUSTOM,
    ),
    Address(
        listOf(StructuredPostalKind.TYPE_HOME, StructuredPostalKind.TYPE_WORK, StructuredPostalKind.TYPE_OTHER),
        StructuredPostalKind.TYPE_CUSTOM,
    ),
    Event(
        listOf(EventKind.TYPE_BIRTHDAY, EventKind.TYPE_ANNIVERSARY, EventKind.TYPE_OTHER),
        EventKind.TYPE_CUSTOM,
    ),
    Relation(
        listOf(
            RelationKind.TYPE_SPOUSE,
            RelationKind.TYPE_PARTNER,
            RelationKind.TYPE_CHILD,
            RelationKind.TYPE_PARENT,
            RelationKind.TYPE_MOTHER,
            RelationKind.TYPE_FATHER,
            RelationKind.TYPE_BROTHER,
            RelationKind.TYPE_SISTER,
            RelationKind.TYPE_FRIEND,
            RelationKind.TYPE_RELATIVE,
            RelationKind.TYPE_MANAGER,
            RelationKind.TYPE_ASSISTANT,
        ),
        RelationKind.TYPE_CUSTOM,
    ),
    ;

    val defaultType: Int get() = types.first()
}

/** Android's own translated name for a type, such as "Mobile" or "Birthday". */
@Composable
internal fun typeLabel(kind: FieldKind, type: Int, custom: String?): String {
    val resources = LocalResources.current
    return when (kind) {
        FieldKind.Phone -> PhoneKind.getTypeLabel(resources, type, custom)

        FieldKind.Email -> EmailKind.getTypeLabel(resources, type, custom)

        FieldKind.Address -> StructuredPostalKind.getTypeLabel(resources, type, custom)

        FieldKind.Event -> when {
            type == EventKind.TYPE_CUSTOM && custom != null -> custom
            else -> resources.getString(EventKind.getTypeResource(type))
        }

        FieldKind.Relation -> RelationKind.getTypeLabel(resources, type, custom)
    }.toString()
}

@Composable
internal fun LabeledValue.label(kind: FieldKind): String = typeLabel(kind, type, label)
