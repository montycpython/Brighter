package com.supernatural.bwriter.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.supernatural.bwriter.R
import com.supernatural.bwriter.cmos.CmosLeafEngine
import com.supernatural.bwriter.data.IllustrationUris
import com.supernatural.bwriter.model.CalculatedLeaf
import com.supernatural.bwriter.model.LeafDisplayType
import com.supernatural.bwriter.model.LeafSide
import com.supernatural.bwriter.model.ManuscriptEntity
import com.supernatural.bwriter.model.MatterType
import com.supernatural.bwriter.ui.theme.BlankLeafColor
import com.supernatural.bwriter.ui.theme.BookGoldDark
import com.supernatural.bwriter.ui.theme.InkBlack
import com.supernatural.bwriter.ui.theme.ParchmentCream
import com.supernatural.bwriter.ui.theme.ParchmentPaper
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeafReaderScreen(
    manuscript: ManuscriptEntity,
    leaves: List<CalculatedLeaf>,
    ownBook: Boolean,
    onBack: () -> Unit,
    onOpenExport: () -> Unit
) {
    var currentSpreadIndex by remember(manuscript.id) { mutableIntStateOf(0) }
    val totalLeaves = leaves.size
    val totalSpreads = maxOf(1, (totalLeaves + 2) / 2)
    if (currentSpreadIndex > totalSpreads - 1) currentSpreadIndex = totalSpreads - 1

    val rectoIndex = currentSpreadIndex * 2
    val versoIndex = rectoIndex - 1

    val versoLeaf = if (versoIndex in leaves.indices) leaves[versoIndex] else null
    val rectoLeaf = if (rectoIndex in leaves.indices) leaves[rectoIndex] else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = manuscript.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif
                        )
                        Text(
                            text = "Spread ${currentSpreadIndex + 1} of $totalSpreads • Leaves ${maxOf(1, versoIndex + 1)}–${rectoIndex + 1} of $totalLeaves",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("btn_back_reader")) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { if (currentSpreadIndex > 0) currentSpreadIndex-- },
                        enabled = currentSpreadIndex > 0,
                        modifier = Modifier.testTag("btn_top_prev_spread")
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous Spread")
                    }
                    IconButton(
                        onClick = { if (currentSpreadIndex < totalSpreads - 1) currentSpreadIndex++ },
                        enabled = currentSpreadIndex < totalSpreads - 1,
                        modifier = Modifier.testTag("btn_top_next_spread")
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next Spread")
                    }
                    IconButton(onClick = onOpenExport, modifier = Modifier.testTag("btn_reader_export")) {
                        Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = "Export PDF", tint = BookGoldDark)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFF1E1E24))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = Color(0xFF2A2A32),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { if (currentSpreadIndex > 0) currentSpreadIndex-- },
                        enabled = currentSpreadIndex > 0,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.testTag("btn_prev_spread")
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Previous Spread", fontSize = 12.sp)
                    }

                    Text(
                        text = "Spread ${currentSpreadIndex + 1} / $totalSpreads",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Button(
                        onClick = { if (currentSpreadIndex < totalSpreads - 1) currentSpreadIndex++ },
                        enabled = currentSpreadIndex < totalSpreads - 1,
                        colors = ButtonDefaults.buttonColors(containerColor = BookGoldDark),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.testTag("btn_next_spread")
                    ) {
                        Text("Next Spread", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(6.dp)),
                shape = RoundedCornerShape(6.dp),
                colors = CardDefaults.cardColors(containerColor = ParchmentPaper),
                border = BorderStroke(1.dp, Color(0xFF4A4036))
            ) {
                Row(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        if (versoLeaf != null) {
                            SingleLeafView(
                                leaf = versoLeaf,
                                manuscript = manuscript,
                                ownBook = ownBook,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            InsideCoverView(manuscript)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(14.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0x22000000),
                                        Color(0x66000000),
                                        Color(0x11000000)
                                    )
                                )
                            )
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        if (rectoLeaf != null) {
                            SingleLeafView(
                                leaf = rectoLeaf,
                                manuscript = manuscript,
                                ownBook = ownBook,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            EndpaperView()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SingleLeafView(
    leaf: CalculatedLeaf,
    manuscript: ManuscriptEntity,
    ownBook: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ParchmentCream, RoundedCornerShape(3.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (!leaf.hasBlindFolio) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leaf.side == LeafSide.VERSO) {
                    Text(
                        text = leaf.pageNumberDisplay,
                        fontFamily = FontFamily.Serif,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.DarkGray
                    )
                    Text(
                        text = leaf.runningHeadVerso.ifBlank { manuscript.title },
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 8.5.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = leaf.runningHeadRecto.ifBlank { leaf.sectionTitle },
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 8.5.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                    Text(
                        text = leaf.pageNumberDisplay,
                        fontFamily = FontFamily.Serif,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.DarkGray
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                thickness = 0.5.dp,
                color = Color(0xFFD4CBBF)
            )
        } else {
            Spacer(modifier = Modifier.height(14.dp))
        }

        when (leaf.displayType) {
            LeafDisplayType.HALF_TITLE -> {
                Spacer(modifier = Modifier.height(60.dp))
                Text(
                    text = leaf.contentSnippet.uppercase(),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            LeafDisplayType.TITLE_PAGE -> {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = manuscript.title,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (manuscript.subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = manuscript.subtitle,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(30.dp))
                Text(
                    text = "by\n${manuscript.effectiveAuthorByline.uppercase()}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(40.dp))
                Text(
                    text = "${manuscript.publisher}\n${manuscript.year}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 9.sp,
                    color = Color.DarkGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            LeafDisplayType.COPYRIGHT -> {
                Spacer(modifier = Modifier.height(40.dp))
                Text(
                    text = leaf.contentSnippet,
                    fontFamily = FontFamily.Serif,
                    fontSize = 8.5.sp,
                    color = Color.DarkGray,
                    lineHeight = 14.sp
                )
            }
            LeafDisplayType.DEDICATION -> {
                Spacer(modifier = Modifier.height(40.dp))
                Text(
                    text = leaf.contentSnippet,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            LeafDisplayType.EPIGRAPH -> {
                Spacer(modifier = Modifier.height(40.dp))
                Text(
                    text = leaf.contentSnippet,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .align(Alignment.CenterHorizontally)
                )
            }
            LeafDisplayType.BLANK_INTENTIONAL -> {
                Spacer(modifier = Modifier.height(80.dp))
                Text(
                    text = "[ This leaf intentionally left blank ]",
                    fontSize = 8.5.sp,
                    fontStyle = FontStyle.Italic,
                    color = BlankLeafColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            LeafDisplayType.TABLE_OF_CONTENTS -> {
                if (leaf.isOpener) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "CONTENTS",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp, 1.dp)
                            .background(BookGoldDark)
                            .align(Alignment.CenterHorizontally)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "CONTENTS (continued)",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.sp,
                        color = Color.DarkGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                val lines = leaf.contentSnippet.lines().filter { it.trim() != "CONTENTS" }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                ) {
                    for (line in lines) {
                        val trimmed = line.trim()
                        if (trimmed.isBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            continue
                        }
                        val (title, pageNum) = CmosLeafEngine.extractTocTitleAndPage(trimmed)
                        if (pageNum.isEmpty()) {
                            Text(
                                text = title,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                color = InkBlack,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = title,
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 9.sp,
                                    color = InkBlack,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = ". . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . ",
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 1.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = pageNum,
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkBlack
                                )
                            }
                        }
                    }
                }
            }
            LeafDisplayType.CHAPTER_OPENER, LeafDisplayType.PART_OPENER -> {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = leaf.sectionTitle,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (leaf.sectionSubtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = leaf.sectionSubtitle,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp, 1.dp)
                        .background(BookGoldDark)
                        .align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (leaf.headerIllustrationUri.isNotBlank()) {
                    IllustrationPreview(
                        uriString = leaf.headerIllustrationUri,
                        caption = leaf.headerIllustrationCaption,
                        maxHeight = 90,
                        ownBook = ownBook
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                ProseParagraphsView(text = leaf.contentSnippet)
            }
            else -> {
                ProseParagraphsView(text = leaf.contentSnippet)

                if (leaf.isCloser && leaf.tailIllustrationUri.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    IllustrationPreview(
                        uriString = leaf.tailIllustrationUri,
                        caption = leaf.tailIllustrationCaption,
                        maxHeight = 55,
                        ownBook = ownBook
                    )
                }
            }
        }

        if (leaf.isOpener && leaf.matterType == MatterType.TEXT_BODY && leaf.pageNumberDisplay.isNotBlank()) {
            Spacer(modifier = Modifier.weight(1f, fill = false))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = leaf.pageNumberDisplay,
                fontFamily = FontFamily.Serif,
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = Color.DarkGray
            )
        }
    }
}

@Composable
fun ProseParagraphsView(text: String) {
    val blocks = remember(text) { groupMarkupBlocks(com.supernatural.bwriter.cmos.BookMarkup.parse(text)) }
    val density = LocalDensity.current
    val bodyTextSizePx = with(density) { 10.sp.toPx() }
    val displayTextSizePx = with(density) { 14.sp.toPx() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (block in blocks) {
            when (block) {
                is MarkupBlock.Paragraph -> {
                    if (block.segments.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                    } else {
                        val withIndent = listOf(
                            com.supernatural.bwriter.cmos.MarkupSegment.Text("    ", 0, 0, 0, 0)
                        ) + block.segments
                        Text(
                            text = com.supernatural.bwriter.cmos.CmosFormatter.toAnnotatedString(withIndent),
                            inlineContent = com.supernatural.bwriter.cmos.CmosFormatter.mathInlineContent(withIndent, bodyTextSizePx, InkBlack),
                            fontFamily = FontFamily.Serif,
                            fontSize = 10.sp,
                            lineHeight = 16.5.sp,
                            color = InkBlack
                        )
                    }
                }
                is MarkupBlock.Code -> {
                    Text(
                        text = block.segment.content,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                        color = InkBlack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x14000000))
                            .padding(8.dp)
                    )
                }
                is MarkupBlock.DisplayMathBlock -> {
                    val bitmap = remember(block.segment.content, displayTextSizePx) {
                        com.supernatural.bwriter.cmos.CmosFormatter.renderMathBitmap(
                            block.segment.content, displayTextSizePx, InkBlack.toArgb()
                        )
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = block.segment.content,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(with(density) { bitmap.height.toDp() })
                        )
                    } else {
                        Text(
                            text = block.segment.content,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = InkBlack,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private sealed interface MarkupBlock {
    data class Paragraph(val segments: List<com.supernatural.bwriter.cmos.MarkupSegment>) : MarkupBlock
    data class Code(val segment: com.supernatural.bwriter.cmos.MarkupSegment.CodeBlock) : MarkupBlock
    data class DisplayMathBlock(val segment: com.supernatural.bwriter.cmos.MarkupSegment.DisplayMath) : MarkupBlock
}

private fun groupMarkupBlocks(
    segments: List<com.supernatural.bwriter.cmos.MarkupSegment>
): List<MarkupBlock> {
    val blocks = ArrayList<MarkupBlock>()
    var current = ArrayList<com.supernatural.bwriter.cmos.MarkupSegment>()
    fun flush(force: Boolean = false) {
        if (current.isNotEmpty() || force) {
            blocks.add(MarkupBlock.Paragraph(current))
            current = ArrayList()
        }
    }
    for (seg in segments) {
        when (seg) {
            is com.supernatural.bwriter.cmos.MarkupSegment.CodeBlock -> {
                flush()
                blocks.add(MarkupBlock.Code(seg))
            }
            is com.supernatural.bwriter.cmos.MarkupSegment.DisplayMath -> {
                flush()
                blocks.add(MarkupBlock.DisplayMathBlock(seg))
            }
            is com.supernatural.bwriter.cmos.MarkupSegment.Text -> {
                val parts = seg.content.split("\n")
                for ((index, part) in parts.withIndex()) {
                    if (index > 0) flush(force = true)
                    if (part.isNotEmpty()) {
                        current.add(
                            com.supernatural.bwriter.cmos.MarkupSegment.Text(part, seg.start, seg.end, seg.start, seg.end)
                        )
                    }
                }
            }
            else -> current.add(seg)
        }
    }
    flush()
    return blocks
}

@Composable
fun IllustrationPreview(
    uriString: String,
    caption: String,
    maxHeight: Int,
    ownBook: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            uriString == "drawable:head_engraving" -> {
                Image(
                    painter = painterResource(id = R.drawable.img_chapter_head_engraving_1786743429212),
                    contentDescription = caption.ifBlank { "Chapter Illustration" },
                    modifier = Modifier
                        .height(maxHeight.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    contentScale = ContentScale.Fit
                )
            }
            uriString == "drawable:tailpiece" -> {
                Image(
                    painter = painterResource(id = R.drawable.img_chapter_tailpiece_1786743439495),
                    contentDescription = caption.ifBlank { "Chapter Tailpiece" },
                    modifier = Modifier
                        .height(maxHeight.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    contentScale = ContentScale.Fit
                )
            }
            else -> {
                if (IllustrationUris.isEmbedded(uriString)) {
                    val bitmap = remember(uriString) {
                        try {
                            val encoded = uriString.substringAfter("base64,", "")
                            val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        } catch (e: Exception) {
                            null
                        }
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = caption.ifBlank { "Chapter Illustration" },
                            modifier = Modifier
                                .height(maxHeight.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else if (IllustrationUris.isLoadable(uriString, ownBook)) {
                    AsyncImage(
                        model = uriString,
                        contentDescription = caption.ifBlank { "Chapter Illustration" },
                        modifier = Modifier
                            .height(maxHeight.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        if (caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = caption,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 8.sp,
                color = Color.DarkGray,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun InsideCoverView(manuscript: ManuscriptEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Book,
            contentDescription = null,
            tint = BookGoldDark.copy(alpha = 0.5f),
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "BWRITER MANUSCRIPT",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = Color.Gray
        )
        Text(
            text = "Inside Front Cover",
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            color = Color.DarkGray
        )
    }
}

@Composable
fun EndpaperView() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "— End of Volume —",
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = 10.sp,
            color = Color.LightGray
        )
    }
}
