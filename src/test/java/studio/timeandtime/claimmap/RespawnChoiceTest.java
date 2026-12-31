package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** เลือกจุดเกิด: เตียงก่อน ไม่มีเตียงจึงกลับ Lobby เท่านั้น (ไม่สุ่มโลกหลัก) */
class RespawnChoiceTest {

	@Test
	void bedWins() {
		assertEquals(RespawnChoice.Kind.BED,
				RespawnChoice.decide(true, false));
	}

	@Test
	void missingBedFallsBackToLobby() {
		assertEquals(RespawnChoice.Kind.LOBBY,
				RespawnChoice.decide(true, true));
	}

	@Test
	void noBedAtAllFallsBackToLobby() {
		assertEquals(RespawnChoice.Kind.LOBBY,
				RespawnChoice.decide(false, false));
	}

	@Test
	void bedStillWinsOnALobbyOnlyBrand() {
		assertEquals(RespawnChoice.Kind.BED,
				RespawnChoice.decide(true, false));
		assertEquals(RespawnChoice.Kind.LOBBY,
				RespawnChoice.decide(true, true));
	}

	@Test
	void onlyLobbyIsNotInTheMainWorld() {
		assertTrue(RespawnChoice.staysInMainWorld(RespawnChoice.Kind.BED));
		assertFalse(RespawnChoice.staysInMainWorld(RespawnChoice.Kind.LOBBY));
	}
}
