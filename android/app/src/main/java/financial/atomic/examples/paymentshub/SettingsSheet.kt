package financial.atomic.examples.paymentshub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import financial.atomic.examples.paymentshub.ui.Brand
import financial.atomic.examples.paymentshub.ui.Card
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TestMerchantsDocs =
    "https://docs.atomicfi.com/paylink/guides/test-merchants#available-test-merchants"

/**
 * What the dashboard's gear opens: the token the app uses, which merchants and credentials to test
 * with, and what the app has done. A pasted token lets you try another user without rebuilding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    token: String,
    pasted: Boolean,
    events: List<Event>,
    onUseToken: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Page) {
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Settings",
            Modifier.weight(1f),
            color = Brand.Ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = onDismiss) {
          Text("Done", color = Brand.Green, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
      }
      Section("Public token") { TokenSection(token, pasted, onUseToken) }
      Section("Test merchants and credentials") { TestCredentials() }
      if (events.isNotEmpty()) Section("Activity") { Card(bordered = true) { ActivityLog(events) } }
    }
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(title, color = Brand.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    content()
  }
}

/** Where the token came from, and a field to paste another. */
@Composable
private fun TokenSection(token: String, pasted: Boolean, onUseToken: (String?) -> Unit) {
  var text by remember { mutableStateOf("") }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
        when {
          token.isEmpty() -> "There's no token yet. Paste one, or set PUBLIC_TOKEN in Settings.kt."
          pasted ->
              "Pasted in this app. It replaces the token in Settings.kt until you switch back."
          else -> "From Settings.kt."
        },
        color = Brand.Secondary,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    )
    if (token.isNotEmpty()) {
      Text(
          masked(token),
          modifier =
              Modifier.fillMaxWidth()
                  .background(Color.White, RoundedCornerShape(10.dp))
                  .padding(horizontal = 12.dp, vertical = 10.dp),
          color = Brand.Ink,
          fontFamily = FontFamily.Monospace,
          fontSize = 13.sp,
      )
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("Paste a public token", color = Brand.Chevron) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = Brand.Green,
                unfocusedBorderColor = Brand.Border,
                cursorColor = Brand.Green,
            ),
        trailingIcon = {
          TextButton(
              onClick = {
                scope.launch {
                  val clip = clipboard.getClipEntry()?.clipData
                  if (clip != null && clip.itemCount > 0) {
                    text = clip.getItemAt(0).text?.toString().orEmpty()
                  }
                }
              }) {
                Text("Paste", color = Brand.Green, fontWeight = FontWeight.Medium)
              }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { onUseToken(text) },
        enabled = text.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Brand.Green),
    ) {
      Text("Use this token", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
    if (pasted) {
      OutlinedButton(
          onClick = { onUseToken(null) },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          border = BorderStroke(1.dp, Brand.Border),
      ) {
        Text(
            if (PUBLIC_TOKEN.isEmpty()) "Remove the pasted token"
            else "Use the token in Settings.kt",
            color = Brand.Ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
      }
    }
    Text(
        "Your server creates tokens with POST /access-token. A new token starts a new session, " +
            "and a pasted one stays on this device.",
        color = Brand.Secondary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
  }
}

/** Which test merchant to pick and what to sign in as. */
@Composable
private fun TestCredentials() {
  Card(bordered = true) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Paragraph(
          buildAnnotatedString {
            bold("Mocky Subscription")
            append(" (one monthly plan), ")
            bold("Mocky Aggregator")
            append(" (subscriptions billed through an app store) or ")
            bold("Mocky Shopping")
            append(" (orders plus a subscription).")
          })
      Paragraph(
          buildAnnotatedString {
            append("Sign in as ")
            code("test-good")
            append(" with any password. Other usernames set a starting state: ")
            code("test-pending-cancel")
            append(", ")
            code("test-cancelled")
            append(", ")
            code("test-pending-pause")
            append(", ")
            code("test-paused")
            append(", or a failure such as ")
            code("test-action-failed")
            append(".")
          })
      Paragraph(
          buildAnnotatedString {
            append("On a real merchant that uses TrueAuth, type ")
            code("test-good")
            append(
                " with no password and wait a moment. It runs as Mocky Subscription under " +
                    "that merchant's name.")
          })
      Paragraph(
          buildAnnotatedString {
            withLink(
                LinkAnnotation.Url(
                    TestMerchantsDocs,
                    TextLinkStyles(SpanStyle(color = Brand.Green, fontWeight = FontWeight.Bold)),
                )) {
                  append("All test merchants and credentials")
                }
          })
    }
  }
}

@Composable
private fun Paragraph(text: AnnotatedString) {
  Text(text, color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp)
}

private fun AnnotatedString.Builder.bold(text: String) =
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text) }

private fun AnnotatedString.Builder.code(text: String) =
    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)) { append(text) }

/** The activity log as a timeline, newest first. */
@Composable
private fun ActivityLog(events: List<Event>) {
  // Ticks so "Now" turns into minutes.
  val now by
      produceState(System.currentTimeMillis()) {
        while (true) {
          delay(30.seconds)
          value = System.currentTimeMillis()
        }
      }
  val newest = events.asReversed()
  Column(Modifier.padding(16.dp)) {
    newest.forEachIndexed { index, event ->
      val last = index == newest.lastIndex
      Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The dot, on one line that joins the events.
        Box(
            Modifier.width(10.dp).fillMaxHeight().drawBehind {
              val dot = 10.dp.toPx()
              drawLine(
                  Brand.Border,
                  Offset(center.x, if (index == 0) dot else 0f),
                  Offset(center.x, if (last) dot else size.height),
                  strokeWidth = 2.dp.toPx(),
              )
            }) {
              Box(
                  Modifier.padding(top = 5.dp)
                      .size(10.dp)
                      .background(if (index == 0) Brand.Green else Brand.Chevron, CircleShape))
            }
        Text(
            event.text,
            Modifier.weight(1f).padding(bottom = if (last) 0.dp else 14.dp),
            color = Brand.Ink,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Text(ago(event.time, now), color = Brand.Tertiary, fontSize = 12.sp, lineHeight = 20.sp)
      }
    }
  }
}

/** The last four characters, which tell tokens apart without showing them. */
private fun tail(token: String) = "••" + token.takeLast(4)

private fun masked(token: String) =
    if (token.length <= 12) tail(token) else "${token.take(8)}…${token.takeLast(4)}"
