package com.messages.core

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import com.messages.core.db.ConversationEntity
import com.messages.core.db.MessageEntity
import com.messages.core.db.Spaces
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class TestTelephonyProvider : ContentProvider() {
    data class Row(
        val id: Long,
        var threadId: Long,
        var address: String,
        var body: String,
        var read: Int,
        var seen: Int = 0,
    )

    val rows = mutableListOf<Row>()
    val updateCalls = mutableListOf<UpdateCall>()
    private var nextId = 1L

    data class UpdateCall(
        val uri: Uri,
        val values: ContentValues?,
        val selection: String?,
        val selectionArgs: Array<out String>?,
    )

    override fun onCreate(): Boolean = true

    fun addRow(
        id: Long = nextId++,
        threadId: Long,
        address: String = "test",
        body: String = "body",
        read: Int = 0,
    ): Row {
        val row = Row(id, threadId, address, body, read)
        rows.add(row)
        return row
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = values?.getAsLong(Telephony.Sms._ID) ?: nextId++
        val threadId = values?.getAsLong(Telephony.Sms.THREAD_ID) ?: 1L
        val address = values?.getAsString(Telephony.Sms.ADDRESS) ?: ""
        val body = values?.getAsString(Telephony.Sms.BODY) ?: ""
        val read = values?.getAsInteger(Telephony.Sms.READ) ?: 0
        rows.add(Row(id, threadId, address, body, read))
        return Uri.parse("$uri/$id")
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        updateCalls.add(UpdateCall(uri, values?.let { ContentValues(it) }, selection, selectionArgs))
        val newRead = values?.getAsInteger(Telephony.Sms.READ) ?: return 0
        val newSeen = values?.getAsInteger(Telephony.Sms.SEEN) ?: 0

        val targetThreadIds = mutableSetOf<Long>()
        if (selection != null) {
            val inMatch = Regex("""(?i)thread_id\s+IN\s*\(([0-9,\s]+)\)""").find(selection)
            if (inMatch != null) {
                val ids = inMatch.groupValues[1].split(',').mapNotNull { it.trim().toLongOrNull() }
                targetThreadIds.addAll(ids)
            }
        }
        if (selectionArgs != null && selectionArgs.isNotEmpty()) {
            selectionArgs.firstOrNull()?.toLongOrNull()?.let { targetThreadIds.add(it) }
        }

        var updatedCount = 0
        for (row in rows) {
            if (targetThreadIds.isEmpty() || row.threadId in targetThreadIds) {
                if (row.read == 0) {
                    row.read = newRead
                    row.seen = newSeen
                    updatedCount++
                }
            }
        }
        return updatedCount
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cols = projection ?: arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.READ,
        )
        val cursor = MatrixCursor(cols)
        for (row in rows) {
            val vals = cols.map { col ->
                when (col) {
                    Telephony.Sms._ID -> row.id
                    Telephony.Sms.THREAD_ID -> row.threadId
                    Telephony.Sms.ADDRESS -> row.address
                    Telephony.Sms.BODY -> row.body
                    Telephony.Sms.READ -> row.read
                    else -> null
                }
            }.toTypedArray()
            cursor.addRow(vals)
        }
        return cursor
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun getType(uri: Uri): String? = null
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MessageRepositoryTest {

    private lateinit var context: Context
    private lateinit var repo: MessageRepository
    private lateinit var smsProvider: TestTelephonyProvider
    private lateinit var mmsProvider: TestTelephonyProvider

    @Before
    fun setUp() {
        MessageRepository.resetForTests()
        context = ApplicationProvider.getApplicationContext()
        smsProvider = Robolectric.buildContentProvider(TestTelephonyProvider::class.java).create("sms").get()
        mmsProvider = Robolectric.buildContentProvider(TestTelephonyProvider::class.java).create("mms").get()
        repo = MessageRepository.get(context)
    }

    @After
    fun tearDown() {
        MessageRepository.resetForTests()
    }

    @Test
    fun markCategoryRead_mustLeaveOtherCategoriesProviderRowsUnread() = runTest {
        val catTransactions = "TRANSACTIONS"
        val catPromo = "PROMO"

        val threadTxn = 101L
        val threadPromo = 202L

        // Insert conversation and message for TRANSACTIONS
        repo.db.conversations().upsert(
            ConversationEntity(
                threadId = threadTxn,
                address = "HDFCBK",
                lastMessage = "Txn Rs 500 debited",
                lastTimestamp = 1_000L,
                category = catTransactions,
                unreadCount = 1,
                space = Spaces.NORMAL,
            )
        )
        repo.db.messages().insert(
            MessageEntity(
                threadId = threadTxn,
                address = "HDFCBK",
                body = "Txn Rs 500 debited",
                normalizedBody = "Txn Rs 500 debited",
                timestamp = 1_000L,
                isOutgoing = false,
                read = false,
                category = catTransactions,
                space = Spaces.NORMAL,
            )
        )

        // Insert conversation and message for PROMO
        repo.db.conversations().upsert(
            ConversationEntity(
                threadId = threadPromo,
                address = "OFFERS",
                lastMessage = "Flat 50% discount",
                lastTimestamp = 2_000L,
                category = catPromo,
                unreadCount = 1,
                space = Spaces.NORMAL,
            )
        )
        repo.db.messages().insert(
            MessageEntity(
                threadId = threadPromo,
                address = "OFFERS",
                body = "Flat 50% discount",
                normalizedBody = "Flat 50% discount",
                timestamp = 2_000L,
                isOutgoing = false,
                read = false,
                category = catPromo,
                space = Spaces.NORMAL,
            )
        )

        // Seed provider rows
        val rowTxn = smsProvider.addRow(id = 1L, threadId = threadTxn, address = "HDFCBK", read = 0)
        val rowPromo = smsProvider.addRow(id = 2L, threadId = threadPromo, address = "OFFERS", read = 0)

        // Mark only TRANSACTIONS category as read
        repo.markCategoryRead(catTransactions)

        // Verify Room states
        assertEquals(0, repo.db.conversations().byThreadId(threadTxn, Spaces.NORMAL)?.unreadCount)
        assertEquals(1, repo.db.conversations().byThreadId(threadPromo, Spaces.NORMAL)?.unreadCount)
        assertTrue(repo.db.messages().listForThread(threadTxn, Spaces.NORMAL).all { it.read })
        assertFalse(repo.db.messages().listForThread(threadPromo, Spaces.NORMAL).all { it.read })

        // Verify Telephony provider states: target category is read, other category remains unread
        assertEquals(1, rowTxn.read)
        assertEquals(0, rowPromo.read)
    }

    @Test
    fun markThreadRead_mustUpdateOnlyTheGivenThread() = runTest {
        val thread1 = 301L
        val thread2 = 302L

        repo.db.conversations().upsert(
            ConversationEntity(
                threadId = thread1,
                address = "+15551111",
                lastMessage = "Message thread 1",
                lastTimestamp = 10_000L,
                unreadCount = 1,
                space = Spaces.NORMAL,
            )
        )
        repo.db.messages().insert(
            MessageEntity(
                threadId = thread1,
                address = "+15551111",
                body = "Message thread 1",
                normalizedBody = "Message thread 1",
                timestamp = 10_000L,
                isOutgoing = false,
                read = false,
                space = Spaces.NORMAL,
            )
        )

        repo.db.conversations().upsert(
            ConversationEntity(
                threadId = thread2,
                address = "+15552222",
                lastMessage = "Message thread 2",
                lastTimestamp = 20_000L,
                unreadCount = 1,
                space = Spaces.NORMAL,
            )
        )
        repo.db.messages().insert(
            MessageEntity(
                threadId = thread2,
                address = "+15552222",
                body = "Message thread 2",
                normalizedBody = "Message thread 2",
                timestamp = 20_000L,
                isOutgoing = false,
                read = false,
                space = Spaces.NORMAL,
            )
        )

        val row1 = smsProvider.addRow(id = 11L, threadId = thread1, address = "+15551111", read = 0)
        val row2 = smsProvider.addRow(id = 22L, threadId = thread2, address = "+15552222", read = 0)

        // Mark only thread1 as read
        repo.markThreadRead(thread1)

        // Room state verification
        assertEquals(0, repo.db.conversations().byThreadId(thread1, Spaces.NORMAL)?.unreadCount)
        assertEquals(1, repo.db.conversations().byThreadId(thread2, Spaces.NORMAL)?.unreadCount)

        // Provider state verification: only thread1 provider row is read, thread2 remains unread
        assertEquals(1, row1.read)
        assertEquals(0, row2.read)
    }

    @Test
    fun lockedSpace_mustNeverTouchTheProvider() = runTest {
        val lockedThreadId = 401L

        repo.db.conversations().upsert(
            ConversationEntity(
                threadId = lockedThreadId,
                address = "+15559999",
                lastMessage = "Secret message",
                lastTimestamp = 30_000L,
                unreadCount = 1,
                space = Spaces.LOCKED,
            )
        )
        repo.db.messages().insert(
            MessageEntity(
                threadId = lockedThreadId,
                address = "+15559999",
                body = "Secret message",
                normalizedBody = "Secret message",
                timestamp = 30_000L,
                isOutgoing = false,
                read = false,
                space = Spaces.LOCKED,
            )
        )

        val lockedRow = smsProvider.addRow(id = 55L, threadId = lockedThreadId, address = "+15559999", read = 0)
        smsProvider.updateCalls.clear()
        mmsProvider.updateCalls.clear()

        // 1. Mark thread read with Spaces.LOCKED
        repo.markThreadRead(lockedThreadId, space = Spaces.LOCKED)

        // Room state updated
        assertEquals(0, repo.db.conversations().byThreadId(lockedThreadId, Spaces.LOCKED)?.unreadCount)
        assertTrue(repo.db.messages().listForThread(lockedThreadId, Spaces.LOCKED).all { it.read })

        // Telephony provider MUST NOT be touched
        assertTrue("SMS provider update must never be called for locked space thread", smsProvider.updateCalls.isEmpty())
        assertTrue("MMS provider update must never be called for locked space thread", mmsProvider.updateCalls.isEmpty())
        assertEquals("Provider row must remain unread", 0, lockedRow.read)

        // 2. Mark category read with Spaces.LOCKED
        repo.markCategoryRead("SECRET", space = Spaces.LOCKED)
        assertTrue("SMS provider update must never be called for locked space category", smsProvider.updateCalls.isEmpty())
        assertTrue("MMS provider update must never be called for locked space category", mmsProvider.updateCalls.isEmpty())
        assertEquals("Provider row must remain unread", 0, lockedRow.read)
    }
}
