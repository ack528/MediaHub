package com.localtg.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException

/**
 * 查看器的数据源:先给已经加载好的条目,翻到接近两端时继续取更多(聊天历史或搜索结果),
 * 这样不会只能翻到聊天页恰好加载过的那一段。
 * loader(cursor, lastId) 往后取,返回 (新条目, 下一个 cursor);下一个 cursor 为 null 表示后面没有了。
 * prevLoader(cursor, firstId) 往前取(列表序号更小的一端),返回 (排在 firstId 前面的条目,按列表顺序;再往前的 cursor),
 * cursor 为 null 表示前面没有了。网页只交给查看器点开项附近的一段,以前没有往前取,翻到第 1 张就翻不动了。
 */
class ViewerFeed(
    initial: List<Item>,
    /** 屏幕上"上一个"(上面那条 / 前一格)是不是列表里序号更大的那一项:聊天流(最新在底部)里是,网格 / 搜索结果里不是;倒序幻灯片也是 */
    val prevIsHigherIndex: Boolean = false,
    /** 从哪个群组打开的(搜索结果等没有就是 null):在查看器里滑到哪一项,退出后这个群组要定位到那一项。 */
    val originDialogId: String? = null,
    val slideSource: SlideSource? = null,
    /** Group shuffle returns to the item where that queue began, even after playback stops. */
    val returnAnchorId: String? = null,
    private val onLoadError: (Exception) -> Unit = { com.localtg.AppLog.w("viewer", "加载更多失败", it) },
    private val prevLoader: (suspend (cursor: String?, firstId: String?) -> Pair<List<Item>, String?>)? = null,
    private val loader: (suspend (cursor: String?, lastId: String?) -> Pair<List<Item>, String?>)? = null,
) {
    val items = mutableStateListOf<Item>().apply { addAll(initial) }
    private var cursor: String? = null
    private var started = false
    var exhausted by mutableStateOf(loader == null)
        private set
    private var headCursor: String? = null
    private var headStarted = false
    /** 前面已经没有了(或者这个来源不支持往前取)。 */
    var headExhausted by mutableStateOf(prevLoader == null)
        private set
    private val loadMutex = Mutex()
    private val headMutex = Mutex()

    /** 已知某一项在整个列表(当前排序和筛选)里的序号和总数:右下角显示"第几 / 共几",而不是"已加载的第几 / 已加载几项"。 */
    private var rankAnchor by mutableStateOf<Pair<String, Int>?>(null)
    var total by mutableStateOf<Int?>(null)
        private set

    fun noteRank(itemId: String, rank: Int, total: Int) {
        if (rank < 0 || total <= 0) return
        rankAnchor = itemId to rank
        this.total = total
    }

    /** items[index] 在整个列表里是第几项(0 起);不知道返回 null。 */
    fun rankOf(index: Int): Int? {
        val (id, rank) = rankAnchor ?: return null
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        return rank + (index - at)
    }

    fun returnPosition(current: Item): Pair<String, String>? = originDialogId?.let { it to (returnAnchorId ?: current.id) }

    suspend fun loadMore(): Boolean = loadMutex.withLock {
        val l = loader ?: return@withLock false
        if (exhausted) return@withLock false
        try {
            val (more, next) = l(if (started) cursor else null, items.lastOrNull()?.id)
            started = true
            val known = items.mapTo(HashSet()) { it.id }
            val added = more.filter { known.add(it.id) }
            items.addAll(added)
            cursor = next
            if (next == null) exhausted = true
            added.isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLoadError(e)
            false
        }
    }

    /**
     * 往前取一页,插到最前面。[apply] 负责真正插入:查看器要在插入的同一个快照里把翻页位置往后挪 n 页
     * (否则插入后的那一帧"当前页"指向别的项,会闪一下、误报当前项),默认直接插入。返回插入了几项;加载失败返回 -1。
     */
    suspend fun loadBefore(apply: suspend (List<Item>) -> Unit = { items.addAll(0, it) }): Int = headMutex.withLock {
        val l = prevLoader ?: return@withLock 0
        if (headExhausted) return@withLock 0
        try {
            val (more, next) = l(if (headStarted) headCursor else null, items.firstOrNull()?.id)
            headStarted = true
            headCursor = next
            if (next == null) headExhausted = true
            val known = items.mapTo(HashSet()) { it.id }
            val added = more.filter { known.add(it.id) }
            if (added.isNotEmpty()) apply(added)
            added.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLoadError(e)
            -1
        }
    }
}
