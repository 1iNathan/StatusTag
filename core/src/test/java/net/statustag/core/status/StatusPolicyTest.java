package net.statustag.core.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatusPolicyTest {

  private static final long NOW = 1_794_500_000_000L;

  private static StatusEntry entry(StatusKind kind, StatusSource source, long age) {
    return new StatusEntry(kind, source, NOW - age, NOW - age);
  }

  @Test
  void unknownPlayersNeedLookup() {
    assertTrue(StatusPolicy.needsFetch(null, NOW));
  }

  @Test
  void liveSourcesNeverNeedLookup() {
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.ONLINE, StatusSource.FRIEND, StatusPolicy.DAY_MS), NOW));
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.BUSY, StatusSource.SELF, StatusPolicy.DAY_MS), NOW));
  }

  @Test
  void syncEntriesExpireAfterFreshWindow() {
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.AWAY, StatusSource.SYNC, StatusPolicy.MINUTE_MS), NOW));
    assertTrue(StatusPolicy.needsFetch(entry(StatusKind.AWAY, StatusSource.SYNC, StatusPolicy.SYNC_FRESH_MS), NOW));
  }

  @Test
  void recentSyncLookupStillHasToAgePastItsRefreshInterval() {
    long refresh = 10L * StatusPolicy.MINUTE_MS;
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.OFFLINE, StatusSource.SYNC, refresh - 1L), NOW));
    assertTrue(StatusPolicy.needsFetch(entry(StatusKind.OFFLINE, StatusSource.SYNC, refresh), NOW));
  }

  @Test
  void activePresenceRefreshesAfterSixMinutes() {
    long refresh = 6L * StatusPolicy.MINUTE_MS;
    for (StatusKind kind : new StatusKind[] {StatusKind.ONLINE, StatusKind.AWAY, StatusKind.BUSY}) {
      assertFalse(StatusPolicy.needsFetch(entry(kind, StatusSource.API, refresh - 1L), NOW), kind.name());
      assertTrue(StatusPolicy.needsFetch(entry(kind, StatusSource.API, refresh), NOW), kind.name());
    }
  }

  @Test
  void offlineInvisibleAndUnknownRefreshAfterTenMinutes() {
    long refresh = 10L * StatusPolicy.MINUTE_MS;
    for (StatusKind kind : new StatusKind[] {StatusKind.OFFLINE, StatusKind.INVISIBLE, StatusKind.UNKNOWN}) {
      assertFalse(StatusPolicy.needsFetch(entry(kind, StatusSource.CACHE, refresh - 1L), NOW), kind.name());
      assertTrue(StatusPolicy.needsFetch(entry(kind, StatusSource.CACHE, refresh), NOW), kind.name());
    }
  }

  @Test
  void hiddenProfilesAndMissingAccountsAreRarelyRechecked() {
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.PROFILE_HIDDEN, StatusSource.API, StatusPolicy.HOUR_MS), NOW));
    assertFalse(StatusPolicy.needsFetch(entry(StatusKind.NO_LABYMOD, StatusSource.CACHE, 12L * StatusPolicy.HOUR_MS), NOW));
    assertTrue(StatusPolicy.needsFetch(entry(StatusKind.NO_LABYMOD, StatusSource.CACHE, StatusPolicy.DAY_MS), NOW));
  }

  @Test
  void uncheckedCacheEntriesNeedLookup() {
    assertTrue(StatusPolicy.needsFetch(new StatusEntry(StatusKind.ONLINE, StatusSource.CACHE, NOW, 0L), NOW));
  }

  @Test
  void asCacheKeepsTheCheckTimeOnlyForLookups() {
    StatusEntry api = entry(StatusKind.OFFLINE, StatusSource.API, StatusPolicy.MINUTE_MS);
    assertEquals(api.checkedAt(), api.asCache().checkedAt());
    assertEquals(StatusSource.CACHE, api.asCache().source());
    assertFalse(StatusPolicy.needsFetch(api.asCache(), NOW));

    StatusEntry friend = entry(StatusKind.BUSY, StatusSource.FRIEND, StatusPolicy.MINUTE_MS);
    assertEquals(0L, friend.asCache().checkedAt());
    assertEquals(friend.updatedAt(), friend.asCache().updatedAt());
    assertTrue(StatusPolicy.needsFetch(friend.asCache(), NOW));

    StatusEntry sync = entry(StatusKind.AWAY, StatusSource.SYNC, StatusPolicy.MINUTE_MS);
    assertEquals(0L, sync.asCache().checkedAt());
    assertTrue(StatusPolicy.needsFetch(sync.asCache(), NOW));
  }

  @Test
  void onlyMojangUuidsAreLookedUp() {
    assertTrue(StatusPolicy.isLookupCandidate(UUID.randomUUID()));
    assertFalse(StatusPolicy.isLookupCandidate(UUID.nameUUIDFromBytes("OfflinePlayer:Steve".getBytes())));
    assertFalse(StatusPolicy.isLookupCandidate(new UUID(0L, 0x1234L)));
  }
}
