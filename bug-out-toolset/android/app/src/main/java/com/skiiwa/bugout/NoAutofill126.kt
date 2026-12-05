package com.skiiwa.bugout

import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.semantics

/**
 * vc126c: in-app search fields opt out of Autofill (no password/address suggestions over "Find in my places").
 * Only the autofill data type is set; selection, long-press, copy/paste and the text toolbar are untouched.
 */
fun Modifier.noAutofill126(): Modifier = this.semantics { contentDataType = ContentDataType.None }
