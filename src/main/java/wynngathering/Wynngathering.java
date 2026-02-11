package wynngathering;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.util.math.BlockPos;
import wynngathering.client.ChatOverride;
import wynngathering.client.PlayerController;
import wynngathering.client.ResourceScanner;
import wynngathering.client.TaskManager;
import wynngathering.config.WynnGatheringConfig;
import wynngathering.event.EventManager;
import wynngathering.event.EventTarget;
import wynngathering.event.events.ClientTickEvent;
import wynngathering.event.events.CommandRegisterEvent;
import wynngathering.event.events.WorldRenderEvent;
import wynngathering.rotation.ClientRotation;
import wynngathering.rotation.RotationFaker;
import wynngathering.rotation.RotationFuck;
import wynngathering.rotation.SmoothRotation;

import java.util.Set;
import java.util.TreeSet;

public class Wynngathering implements ModInitializer {
    private static Wynngathering instance;

    public static Wynngathering getInstance() {
        return instance;
    }
    static {
        instance = new Wynngathering();
    }


    @Override
    public void onInitialize() {
        ClientCommandRegistrationCallback.EVENT.register(Wynngathering::registerCommands);
        EventManager.register(new RotationFuck());
        EventManager.register(new ClientRotation());
        EventManager.register(new RotationFaker());
        EventManager.register(new SmoothRotation());
        EventManager.register(new ChatOverride());
        EventManager.register(new ResourceScanner());
        EventManager.register(new TaskManager());
        EventManager.register(new WynnGatheringConfig());
        EventManager.register(new PlayerController());
        EventManager.register(this);
    }

    @EventTarget
    public void onTick(ClientTickEvent event){
//        ClientRotation.getInstance().clientLook(RotationUtils.toRotation(new BlockPos(0,0,0)),100,()->{});
    }
    @EventTarget
    public void onRender(WorldRenderEvent event){


    }

    public static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandRegistryAccess registryAccess) {
        new CommandRegisterEvent(dispatcher, registryAccess).call();
    }

    private Set<BlockPos> resources = new TreeSet<>();

    public void startScanning() {
        resources.clear();
    }

    public Set<BlockPos> getResources() {
        return resources;
    }

    public void addResource(BlockPos pos) {
        resources.add(pos);
    }

    public void StopScanning() {
    }





}
