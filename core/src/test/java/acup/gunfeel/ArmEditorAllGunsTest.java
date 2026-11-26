package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

// ArmEditorTest on every gun of the jar (./gradlew slowTest): six minutes in one JVM, so cut in ArmEditorTest.ALL_SHARDS
// classes, one shard each, that the slowTest's JVMs run side by side; the last to finish checks the shards together.
class ArmEditorAllGunsTest {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 0, ArmEditorTest.ALL_SHARDS);
    }
}

class ArmEditorAllGuns1Test {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 1, ArmEditorTest.ALL_SHARDS);
    }
}

class ArmEditorAllGuns2Test {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 2, ArmEditorTest.ALL_SHARDS);
    }
}

class ArmEditorAllGuns3Test {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 3, ArmEditorTest.ALL_SHARDS);
    }
}

class ArmEditorAllGuns4Test {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 4, ArmEditorTest.ALL_SHARDS);
    }
}

class ArmEditorAllGuns5Test {
    @Test
    @Tag("slow")
    void everyControlOfEveryGunDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(null, "all", 5, ArmEditorTest.ALL_SHARDS);
    }
}

// the quick run's second shard (ArmEditorTest has the first), in the test task
class ArmEditorQuick1Test {
    @Test
    void everyControlDoesSomethingOrSaysWhyNot() throws Exception {
        ArmEditorTest.sweepShard(ArmEditorTest.QUICK, "quick", 1, ArmEditorTest.QUICK_SHARDS);
    }
}

// the shards are ALL_SHARDS and QUICK_SHARDS classes
class ArmEditorShardsTest {
    @Test
    void everyShardHasItsClass() throws Exception {
        for (int k = 1; k < ArmEditorTest.ALL_SHARDS; k++) Class.forName("acup.gunfeel.ArmEditorAllGuns" + k + "Test");
        org.junit.jupiter.api.Assertions.assertThrows(ClassNotFoundException.class,
                () -> Class.forName("acup.gunfeel.ArmEditorAllGuns" + ArmEditorTest.ALL_SHARDS + "Test"));
        assertEquals(2, ArmEditorTest.QUICK_SHARDS, "ArmEditorTest and ArmEditorQuick1Test");
    }
}
