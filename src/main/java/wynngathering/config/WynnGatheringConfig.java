package wynngathering.config;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.minecraft.command.argument.TextArgumentType;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import wynngathering.event.EventTarget;
import wynngathering.event.events.CommandRegisterEvent;

import java.util.HashMap;

public class WynnGatheringConfig {
    // behavior of when no resource respawn
    ValueCycle valueCycle = new ValueCycle(0,"Stay","Move to first","Stop entirely");

    private HashMap<String, ValueCycle> options = new HashMap<>();


    @EventTarget
    public void onCommandRegister(CommandRegisterEvent event) {
        event.getDispatcher().register(
                ClientCommandManager.literal("wgconfig")
                        .executes(context -> {

                            return 1;
                        })
                        .then(ClientCommandManager.literal("next")
                                .then(ClientCommandManager.argument("name", TextArgumentType.text(event.getRegistryAccess()))
                                        // wgconfig next <name>
                                        .executes(context -> {

                                            return 1;
                                        })
                                ))
                        .then(ClientCommandManager.literal("prev")
                                .then(ClientCommandManager.argument("name", TextArgumentType.text(event.getRegistryAccess()))
                                        // wgconfig prev <name>
                                        .executes(context -> {

                                            return 1;
                                        })
                                ))
                        .then(ClientCommandManager.literal("set")
                                .then(ClientCommandManager.argument("name", TextArgumentType.text(event.getRegistryAccess()))
                                        // wgconfig set <name>
                                        .executes(context -> {

                                            return 1;
                                        })
                                ))
                        .then(ClientCommandManager.literal("close")
                                .executes(context -> {

                                    return 1;
                                })
                        ));

    }
    public Text generateConfigMessage(String configKey) {
        Text.of("[configKey]");
        Text.of("[Next]").getStyle().withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.of("Set to next option"))).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wgconfig next [Config Name]"));
        Text.of("[Prev]").getStyle().withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.of("Set to prev option"))).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wgconfig prev [Config Name]"));
        Text.of("[reset]").getStyle().withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.of("Set to next option"))).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wgconfig reset [Config Name]"));
        Text.of("[current]").getStyle().withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.of("Set to next option")));

        return null;
    }

}
