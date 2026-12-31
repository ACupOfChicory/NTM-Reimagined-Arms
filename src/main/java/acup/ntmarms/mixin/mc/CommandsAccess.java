package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.ExecutionContext;

// The commands running now. The game puts a command run from within another off till that one is done; a raid's condition
// needs its function's answer at once (AiFacts)
@Mixin(Commands.class)
public interface CommandsAccess {
    @Accessor("CURRENT_EXECUTION_CONTEXT")
    static ThreadLocal<ExecutionContext<CommandSourceStack>> ntmarms$running() {
        throw new AssertionError();
    }
}
