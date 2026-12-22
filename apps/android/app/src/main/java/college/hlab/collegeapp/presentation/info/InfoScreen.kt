package college.hlab.collegeapp.presentation.info

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.infrastructure.staticdata.CollegeInfo
import college.hlab.collegeapp.infrastructure.staticdata.InfoSection
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.DisclosureChevron
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme

/** Web 版 `InfoView.tsx` の移植。本文中の URL はタップできるリンクにする。設定のシート内に push して表示する */
@Composable
fun InfoScreen() {
    var openTitle by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(containerColor = DS.background, topBar = { ScreenTopBar("各種情報") }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            items(CollegeInfo.sections, key = { it.id }) { section ->
                val isOpen = openTitle == section.title
                SectionCard(section, isOpen) { openTitle = if (isOpen) null else section.title }
            }
        }
    }
}

@Composable
private fun SectionCard(section: InfoSection, isOpen: Boolean, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(section.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text, modifier = Modifier.weight(1f))
            DisclosureChevron(isOpen)
        }
        AnimatedVisibility(isOpen) {
            SelectionContainer {
                Text(
                    linkified(section.body),
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = DS.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
                )
            }
        }
        Hairline(Modifier.padding(start = 16.dp))
    }
}

private val urlRegex = Regex("""https?://[^\s　]+""")

/** Web 版の `linkify()` 相当。本文中の http(s) URL だけをリンクにする */
@Composable
private fun linkified(text: String): AnnotatedString {
    val style = TextLinkStyles(SpanStyle(color = DS.accent, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        var cursor = 0
        for (match in urlRegex.findAll(text)) {
            append(text.substring(cursor, match.range.first))
            withLink(LinkAnnotation.Url(match.value, style)) { append(match.value) }
            cursor = match.range.last + 1
        }
        append(text.substring(cursor))
    }
}
