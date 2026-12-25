package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.hbm.blockentity.door.BlastDoorBlockEntity;

// The blast door's state says open from the moment it starts to move, with the leaf still in the way: only its block
// entity tells the two apart, and a bullet must not meet the open door's shape until it has stopped
// (StructureCells.atRest takes 0 and 1).
class BlastDoor26Test {
    @Test
    void openOnlyWhenItHasStopped() {
        assertEquals(0, NtmApi.blastPhase(BlastDoorBlockEntity.SEALED, false));
        assertEquals(1, NtmApi.blastPhase(BlastDoorBlockEntity.RETRACTED, true));
        assertEquals(3, NtmApi.blastPhase(BlastDoorBlockEntity.TRAVELLING, true));
        assertEquals(2, NtmApi.blastPhase(BlastDoorBlockEntity.TRAVELLING, false));
    }
}
