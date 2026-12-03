package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class CastSheetLogicTest {

    private fun device(
        id: String,
        name: String = id,
        state: CastRowState = CastRowState.AVAILABLE,
        isCurrentOutput: Boolean = false,
        kind: CastDeviceKind = CastDeviceKind.CAST
    ) = CastDeviceUi(id = id, name = name, kind = kind, state = state, isCurrentOutput = isCurrentOutput)

    private fun phone(isCurrentOutput: Boolean) = device(
        id = CAST_PHONE_DEVICE_ID,
        name = "This phone",
        state = if (isCurrentOutput) CastRowState.CONNECTED else CastRowState.AVAILABLE,
        isCurrentOutput = isCurrentOutput,
        kind = CastDeviceKind.PHONE
    )

    // Row state

    @Test
    fun `selected route that is still connecting shows connecting, not connected`() {
        val state = castRouteRowState(
            isSelectedRoute = true,
            isCastConnecting = true,
            isRemotePlaybackActive = true,
            hasFailed = false
        )
        assertThat(state).isEqualTo(CastRowState.CONNECTING)
    }

    @Test
    fun `selected route counts as connected only once remote playback is active`() {
        assertThat(
            castRouteRowState(
                isSelectedRoute = true,
                isCastConnecting = false,
                isRemotePlaybackActive = true,
                hasFailed = false
            )
        ).isEqualTo(CastRowState.CONNECTED)
        assertThat(
            castRouteRowState(
                isSelectedRoute = true,
                isCastConnecting = false,
                isRemotePlaybackActive = false,
                hasFailed = false
            )
        ).isEqualTo(CastRowState.AVAILABLE)
    }

    @Test
    fun `another route stays available while a different one is playing`() {
        val state = castRouteRowState(
            isSelectedRoute = false,
            isCastConnecting = false,
            isRemotePlaybackActive = true,
            hasFailed = false
        )
        assertThat(state).isEqualTo(CastRowState.AVAILABLE)
    }

    @Test
    fun `failed route shows failed, even if the router still has it selected`() {
        val state = castRouteRowState(
            isSelectedRoute = true,
            isCastConnecting = false,
            isRemotePlaybackActive = false,
            hasFailed = true
        )
        assertThat(state).isEqualTo(CastRowState.FAILED)
    }

    @Test
    fun `a new attempt on a failed route shows connecting`() {
        val state = castRouteRowState(
            isSelectedRoute = true,
            isCastConnecting = true,
            isRemotePlaybackActive = false,
            hasFailed = true
        )
        assertThat(state).isEqualTo(CastRowState.CONNECTING)
    }

    @Test
    fun `tapped route shows connecting before the session starts`() {
        val state = castRouteRowState(
            isSelectedRoute = false,
            isCastConnecting = false,
            isRemotePlaybackActive = false,
            hasFailed = false,
            isAwaitingSession = true
        )
        assertThat(state).isEqualTo(CastRowState.CONNECTING)
    }

    // Ordering

    @Test
    fun `phone is first when it is the output`() {
        val ordered = orderCastDevices(
            devices = listOf(device("b"), device("a"), phone(isCurrentOutput = true)),
            recentIds = emptyList(),
            firstSeenIds = listOf("b", "a")
        )
        assertThat(ordered.map { it.id }).containsExactly(CAST_PHONE_DEVICE_ID, "b", "a").inOrder()
    }

    @Test
    fun `current output comes first, then the phone, then recent, then the rest`() {
        val ordered = orderCastDevices(
            devices = listOf(
                phone(isCurrentOutput = false),
                device("other"),
                device("recentOld"),
                device("playing", state = CastRowState.CONNECTED, isCurrentOutput = true),
                device("recentNew")
            ),
            recentIds = listOf("recentNew", "recentOld"),
            firstSeenIds = listOf("other", "recentOld", "playing", "recentNew")
        )
        assertThat(ordered.map { it.id })
            .containsExactly("playing", CAST_PHONE_DEVICE_ID, "recentNew", "recentOld", "other")
            .inOrder()
    }

    @Test
    fun `connecting device moves to the top, below nothing but the current output`() {
        val ordered = orderCastDevices(
            devices = listOf(
                phone(isCurrentOutput = true),
                device("a"),
                device("b", state = CastRowState.CONNECTING)
            ),
            recentIds = emptyList(),
            firstSeenIds = listOf("a", "b")
        )
        assertThat(ordered.map { it.id }).containsExactly(CAST_PHONE_DEVICE_ID, "b", "a").inOrder()
    }

    @Test
    fun `a newly found device goes to the end instead of reshuffling the list`() {
        val before = listOf(phone(isCurrentOutput = true), device("zeta"), device("mid"))
        val seenBefore = rememberFirstSeen(emptyList(), before.map { it.id })
        val orderBefore = orderCastDevices(before, emptyList(), seenBefore).map { it.id }

        val after = listOf(device("alpha")) + before
        val seenAfter = rememberFirstSeen(seenBefore, after.map { it.id })
        val orderAfter = orderCastDevices(after, emptyList(), seenAfter).map { it.id }

        assertThat(orderAfter).containsExactlyElementsIn(orderBefore + "alpha").inOrder()
    }

    @Test
    fun `a failed device keeps its place`() {
        val seen = listOf("a", "b", "c")
        val ordered = orderCastDevices(
            devices = listOf(
                phone(isCurrentOutput = true),
                device("a"),
                device("b", state = CastRowState.FAILED),
                device("c")
            ),
            recentIds = emptyList(),
            firstSeenIds = seen
        )
        assertThat(ordered.map { it.id }).containsExactly(CAST_PHONE_DEVICE_ID, "a", "b", "c").inOrder()
    }

    @Test
    fun `unseen devices fall back to name order and duplicates are dropped`() {
        val ordered = orderCastDevices(
            devices = listOf(device("2", name = "beta"), device("1", name = "Alpha"), device("2", name = "beta")),
            recentIds = emptyList(),
            firstSeenIds = emptyList()
        )
        assertThat(ordered.map { it.id }).containsExactly("1", "2").inOrder()
    }

    // First seen

    @Test
    fun `first seen keeps ids that went away and returns the same list when nothing is new`() {
        val seen = listOf("a", "b")
        assertThat(rememberFirstSeen(seen, listOf("b"))).isSameInstanceAs(seen)
        assertThat(rememberFirstSeen(seen, listOf("c", "a", "c"))).containsExactly("a", "b", "c").inOrder()
    }

    // Recently used

    @Test
    fun `most recently used device goes to the front without duplicates`() {
        assertThat(pushRecentDevice(listOf("a", "b", "c"), "c")).containsExactly("c", "a", "b").inOrder()
        assertThat(pushRecentDevice(emptyList(), "a")).containsExactly("a")
    }

    @Test
    fun `recent list is capped and never holds the phone`() {
        assertThat(pushRecentDevice(listOf("a", "b"), "c", max = 2)).containsExactly("c", "a").inOrder()
        assertThat(pushRecentDevice(listOf("a"), CAST_PHONE_DEVICE_ID)).containsExactly("a")
        assertThat(pushRecentDevice(listOf("a"), " ")).containsExactly("a")
    }

    @Test
    fun `recent devices survive being stored`() {
        val ids = listOf("com.google.android.gms/.cast.media.CastMediaRouteProviderService:abc", "bluetooth_AA:BB")
        assertThat(decodeRecentDevices(encodeRecentDevices(ids))).containsExactlyElementsIn(ids).inOrder()
        assertThat(decodeRecentDevices(null)).isEmpty()
        assertThat(decodeRecentDevices("a\n\n a \nb")).containsExactly("a", "b").inOrder()
    }
}
