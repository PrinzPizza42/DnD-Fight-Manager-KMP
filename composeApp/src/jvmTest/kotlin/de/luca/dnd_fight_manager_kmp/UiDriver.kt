package de.luca.dnd_fight_manager_kmp

import androidx.compose.runtime.Composable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import java.io.File

/** Uses a screen like a person: finds things by their label, clicks and types. */
@OptIn(InternalComposeUiApi::class)
class UiDriver private constructor(private val scene: ComposeScene, private val surface: Surface, private val owners: List<SemanticsOwner>) {
    private val keySource = object : java.awt.Component() {}

    private fun render() {
        surface.canvas.clear(org.jetbrains.skia.Color.WHITE)
        scene.render(surface.canvas.asComposeCanvas(), System.nanoTime())
    }

    suspend fun frames(count: Int = 12) = repeat(count) {
        render()
        delay(16)
    }

    private fun nodes(): List<SemanticsNode> {
        fun flatten(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::flatten)
        return owners.flatMap { flatten(it.unmergedRootSemanticsNode) }
    }

    private fun labelOf(node: SemanticsNode): String? =
        node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.takeIf { it.isNotEmpty() }
            ?: node.config.getOrNull(SemanticsProperties.EditableText)?.text?.takeIf { it.isNotEmpty() }
            ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("")

    val labels: List<String> get() = nodes().mapNotNull(::labelOf)

    fun isShown(text: String) = labels.any { text in it }

    suspend fun waitFor(what: String = "", condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            check(System.nanoTime() < deadline) { "$what did not happen, shown: $labels" }
            frames(4)
        }
    }

    suspend fun waitForText(text: String) = waitFor("'$text'") { isShown(text) }

    /** Bounds in the window of the [index]th element with exactly this label. */
    fun boundsOf(label: String, index: Int = 0): Rect = nodes().filter { labelOf(it) == label }[index].boundsInWindow

    /** Clicks the [index]th element with exactly this label. */
    suspend fun click(label: String, index: Int = 0) {
        waitFor("'$label' number $index") { nodes().count { labelOf(it) == label } > index }
        clickAt(boundsOf(label, index).center)
    }

    /** For popups: what they cover is still found, but comes first. */
    suspend fun clickLast(label: String) {
        waitFor("'$label'") { nodes().any { labelOf(it) == label } }
        click(label, nodes().count { labelOf(it) == label } - 1)
    }

    suspend fun clickAt(position: Offset) {
        for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) {
            scene.sendPointerEvent(type, position)
            frames(2)
        }
        frames()
    }

    suspend fun type(text: String) {
        for (char in text) {
            val typed = java.awt.event.KeyEvent(keySource, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, 0, char)
            scene.sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = char.code, nativeEvent = typed))
            frames(2)
        }
    }

    /** Renders in between, because shortcuts here are states that a LaunchedEffect has to see. */
    suspend fun press(key: Key, alt: Boolean = false, shift: Boolean = false) {
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isAltPressed = alt, isShiftPressed = shift))
        frames(4)
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isAltPressed = alt, isShiftPressed = shift))
        frames()
    }

    /** The color of one pixel as 0xAARRGGBB. */
    fun colorAt(position: Offset): Int {
        render()
        val bitmap = Bitmap().apply { allocN32Pixels(surface.width, surface.height) }
        surface.readPixels(bitmap, 0, 0)
        return bitmap.getColor(position.x.toInt(), position.y.toInt())
    }

    /** Only if the variable SHOTS names a folder. */
    suspend fun screenshot(name: String) {
        val folder = System.getenv("SHOTS") ?: return
        frames()
        File(folder, "$name.png").writeBytes(surface.makeImageSnapshot().encodeToData()!!.bytes)
    }

    companion object {
        /** The default window leaves 784 x 563 for its content. */
        fun run(width: Int = 784, height: Int = 563, content: @Composable () -> Unit, test: suspend UiDriver.(CoroutineScope) -> Unit) =
            runBlocking<Unit>(Dispatchers.Main) {
                val owners = mutableListOf<SemanticsOwner>()
                val listener = object : PlatformContext.SemanticsOwnerListener {
                    override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) { owners += semanticsOwner }
                    override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) { owners -= semanticsOwner }
                    override fun onSemanticsChange(semanticsOwner: SemanticsOwner) = Unit
                    override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) = Unit
                }
                val platform = object : PlatformContext by PlatformContext.Empty {
                    override val semanticsOwnerListener = listener
                }
                val scene = CanvasLayersComposeScene(size = IntSize(width, height), coroutineContext = coroutineContext, platformContext = platform)
                try {
                    scene.setContent(content)
                    UiDriver(scene, Surface.makeRasterN32Premul(width, height), owners).apply { frames() }.test(this)
                } finally {
                    scene.close()
                }
            }
    }
}
