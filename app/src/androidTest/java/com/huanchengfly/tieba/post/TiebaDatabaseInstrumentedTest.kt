package com.huanchengfly.tieba.post

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.models.database.FloorBookmark
import com.huanchengfly.tieba.post.models.database.History
import com.huanchengfly.tieba.post.models.database.ThreadSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TiebaDatabaseInstrumentedTest {
    private lateinit var db: TiebaDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TiebaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun accountUpsertByUidPreservesRowId() {
        val dao = db.accountDao()
        val firstId = dao.upsertByUid(Account(uid = "u1", name = "alice", bduss = "b1"))
        val secondId = dao.upsertByUid(Account(uid = "u1", name = "alice_new", bduss = "b2"))
        assertEquals(firstId, secondId)
        val loaded = dao.findByUid("u1")
        assertNotNull(loaded)
        assertEquals("alice_new", loaded!!.name)
        assertEquals(1, dao.getAll().size)
    }

    @Test
    fun draftHistoryBookmarkSnapshotAndSearchCrudWork() {
        val draftDao = db.draftDao()
        draftDao.upsertByHash("h1", "hello")
        draftDao.upsertByHash("h1", "updated")
        assertEquals("updated", draftDao.findByHash("h1")?.content)
        assertEquals(1, draftDao.count())
        draftDao.deleteByHash("h1")
        assertNull(draftDao.findByHash("h1"))

        val historyDao = db.historyDao()
        historyDao.insert(History(title = "T1", data = "100", type = 2, timestamp = 10L, count = 1))
        historyDao.insert(History(title = "T2", data = "200", type = 2, timestamp = 20L, count = 1))
        val ordered = historyDao.getByType(2, 10, 0)
        assertEquals(listOf("200", "100"), ordered.map { it.data })
        historyDao.trimToMaxRows(1)
        assertEquals(1, historyDao.count())

        val bookmarkDao = db.floorBookmarkDao()
        bookmarkDao.insertReplace(FloorBookmark(threadId = "9", postId = "p2", floor = 5, note = "n2"))
        bookmarkDao.insertReplace(FloorBookmark(threadId = "9", postId = "p1", floor = 2, note = "n1"))
        bookmarkDao.insertReplace(FloorBookmark(threadId = "9", postId = "p1", floor = 2, note = "n1_updated"))
        val bookmarks = bookmarkDao.findByThreadId("9")
        assertEquals(listOf(2, 5), bookmarks.map { it.floor })
        assertEquals("n1_updated", bookmarks.first().note)

        val snapshotDao = db.threadSnapshotDao()
        snapshotDao.upsertByThreadId(ThreadSnapshot(threadId = "t1", title = "V1", floorCount = 3, updateTime = 100L))
        snapshotDao.upsertByThreadId(ThreadSnapshot(threadId = "t1", title = "V2", floorCount = 5, updateTime = 200L))
        assertEquals(1, snapshotDao.count())
        assertEquals("V2", snapshotDao.findByThreadId("t1")?.title)

        val blockDao = db.blockDao()
        val ids = blockDao.insertAll(listOf(Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD)))
        assertEquals(1, ids.size)
        blockDao.deleteByCategory(Block.CATEGORY_BLACK_LIST)
        assertEquals(0, blockDao.getAll().size)

        val searchDao = db.searchHistoryDao()
        searchDao.upsertByContent("kotlin", 10L)
        searchDao.upsertByContent("room", 20L)
        searchDao.upsertByContent("kotlin", 30L)
        assertEquals(listOf("kotlin", "room"), searchDao.getAllDesc().map { it.content })

        val postSearchDao = db.searchPostHistoryDao()
        postSearchDao.upsertByContent("bug", "android", 100L)
        assertEquals(1, postSearchDao.getAllDesc().size)

        val topForumDao = db.topForumDao()
        topForumDao.upsertByForumId("f1")
        topForumDao.upsertByForumId("f1")
        assertEquals(1, topForumDao.getAll().size)
        topForumDao.deleteByForumId("f1")
        assertEquals(0, topForumDao.getAll().size)
    }
}
