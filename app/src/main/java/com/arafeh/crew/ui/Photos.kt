package com.arafeh.crew.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picture the person adds to what they write. It lives in a file of the cache, so it stays when the screen turns. */
class Adding(private val file: MutableState<String?>, val busy: MutableState<Boolean>, val failed: MutableState<Boolean>, val pick: () -> Unit, val shoot: () -> Unit, private val context: android.content.Context) {
    private fun at() = file.value?.let { java.io.File(context.cacheDir, "photos/$it") }
    val here get() = file.value != null
    val name get() = file.value
    fun read(): String? = try { at()?.readText() } catch (_: java.io.IOException) { null }
    fun clear() { at()?.delete(); file.value = null; failed.value = false }
}
@Composable fun rememberAdding(): Adding {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val s = shell
    val file = rememberSaveable { mutableStateOf<String?>(null) }; val busy = remember { mutableStateOf(false) }; val failed = remember { mutableStateOf(false) }; var shot by rememberSaveable { mutableStateOf<String?>(null) }
    fun take(uri: Uri?) { if (uri == null) return
        busy.value = true; failed.value = false
        scope.launch {
            val name = "add-${System.currentTimeMillis()}.txt"
            val ok = withContext(Dispatchers.Default) { Pictures.pack(context, uri, s.crew.link.maxItem)?.let { try { java.io.File(context.cacheDir, "photos").mkdirs(); java.io.File(context.cacheDir, "photos/$name").writeText(it); true } catch (_: java.io.IOException) { false } } ?: false }
            busy.value = false; if (ok) file.value = name else failed.value = true
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { take(it) }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) take(shot?.let(Uri::parse)) }
    return remember { Adding(file, busy, failed,
        { try { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: android.content.ActivityNotFoundException) { failed.value = true } },
        { try { val to = Pictures.photo(context); shot = to.toString(); shoot.launch(to) } catch (_: android.content.ActivityNotFoundException) { failed.value = true } }, context) }
}
/** The picture that was added, with a way to take it off again. */
@Composable fun Added(a: Adding, size: Dp = 46.dp, modifier: Modifier = Modifier) {
    if (a.failed.value) { Say("That picture can't be used", 13f, look.bad, modifier = modifier); return }
    if (a.busy.value) { Box(modifier.size(size).shimmer(RoundedCornerShape(10.dp))); return }
    val name = a.name ?: return
    val picture by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { a.read()?.let(Pictures::preview) } }
    Box(modifier.size(size + 12.dp).tap(says = "Remove the picture") { a.clear() }) {
        picture?.let { Image(it.asImageBitmap(), "Your picture", Modifier.align(Alignment.BottomStart).size(size).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) } ?: Box(Modifier.align(Alignment.BottomStart).size(size).shimmer(RoundedCornerShape(10.dp)))
        Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(look.line), Alignment.Center) { Sign(Icon.Close, 13f, look.text) }
    }
}

@Composable private fun rememberPicture(ref: String): Bitmap? { val s = shell
    val at by remember(ref) { s.crew.heavy("picture", ref).map { r -> (r as? Picture)?.let(Pictures::read) }.flowOn(Dispatchers.Default) }.collectAsState(Pictures[ref]); return at }

/** A picture of a record: the small one, which opens the full one. */
@Composable fun Shot(p: Pic, modifier: Modifier = Modifier) { val s = shell; val b = rememberPicture(p.ref); val f = rememberFetch("picture", p.ref, b != null, true); val shape = RoundedCornerShape(12.dp); val soft = Modifier.appears(b != null)
    if (b != null) Image(b.asImageBitmap(), p.name.ifEmpty { "Picture" }, modifier.then(soft).tap(shape, "Open") { s.go(Route("picture", p.ref, p.name)) }.background(look.card2), contentScale = ContentScale.Crop)
    else if (f == Fetch.Loading) Box(modifier.late().shimmer(shape))
    else Box(modifier.clip(shape).background(look.card2).tap(says = "Try again") { s.crew.open("picture", p.ref, force = true) }, Alignment.Center) { Sign(Icon.Camera, 22f, look.faint, "Picture that isn't here") }
}
/** As wide as the picture is, for a height of 96. */
@Composable fun PictureRow(all: List<Pic>, modifier: Modifier = Modifier, side: Dp = 20.dp) { if (all.isEmpty()) return
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side), Arrangement.spacedBy(10.dp)) { all.forEach { p -> key(p.ref) { Shot(p, Modifier.size((96f * (if (p.w > 0 && p.h > 0) p.w.toFloat() / p.h else 1f)).coerceIn(64f, 220f).dp, 96.dp)) } } }
}

@Composable fun PictureScreen(ref: String, name: String) { val s = shell; val small = rememberPicture(ref); val big = rememberPicture("$ref/full"); val f = rememberFetch("picture", "$ref/full", big != null, true)
    var zoom by remember { mutableFloatStateOf(1f) }; var move by remember { mutableStateOf(Offset.Zero) }
    val hand = rememberTransformableState { z, pan, _ -> zoom = (zoom * z).coerceIn(1f, 6f); move = if (zoom == 1f) Offset.Zero else move + pan }
    Column(Modifier.fillMaxSize()) {
        Bar(name.ifEmpty { "Picture" }, if (big == null && small != null) when (f) { Fetch.Loading -> "Getting the full one"; Fetch.Away -> offTitle(s.world); is Fetch.Failed -> f.text } else null)
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp)).background(look.strip).pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (zoom > 1f) { zoom = 1f; move = Offset.Zero } else zoom = 2.5f }) }.transformable(hand), Alignment.Center) {
            (big ?: small)?.let { Image(it.asImageBitmap(), name.ifEmpty { "Picture" }, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = move.x; translationY = move.y }) } ?: Missing(f, "picture", "$ref/full") { Box(Modifier.padding(24.dp).fillMaxWidth().height(260.dp).late().shimmer(RoundedCornerShape(14.dp))) }
        }
    }
}
