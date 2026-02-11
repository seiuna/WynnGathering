package wynngathering.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Colors;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import wynngathering.event.EventTarget;
import wynngathering.event.events.ClientTickEvent;
import wynngathering.event.events.CommandRegisterEvent;
import wynngathering.event.events.WorldRenderEvent;

import java.util.*;
import java.util.List;

/**
 * Scans and identifies resources in the Wynncraft world based on entity names.
 * Includes start scanning task and stop scanning task management finally returns found resources.
 */
public class ResourceScanner {

    public static class WynnResource {
        String type;
        BlockPos location;
        Vec3d lookAt;
        String subtype;
        Boolean isAvailable;
        String left;
        String right;
        int minLevel;
        // 不同点位但是是一个资源
        private Set<WynnResource> sameResources=new HashSet<>();


        public Boolean getAvailable() {
            return isAvailable;
        }

        public void setAvailable(Boolean available) {
            isAvailable = available;
        }

        public int getMinLevel() {
            return minLevel;
        }

        public void setMinLevel(int minLevel) {
            this.minLevel = minLevel;
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, location, subtype);
        }

        @Override
        public boolean equals(Object obj) {



            if (!(obj instanceof WynnResource)) {
                return false;
            }



            WynnResource other = (WynnResource) obj;
            if(other.type==null&&other.subtype==null&&other.location!=null){
                if(this.location.equals(other.location)){
                    return true;
                }
                for (WynnResource res:sameResources){
                    if(res.location.equals(other.location)){
                        return true;
                    }
                }
                return false;
            }
            if(this.type.equals("Woodcutting")) {
                assert other.type != null;
                if (other.type.equals("Woodcutting")) {
                    if (this.location.isWithinDistance(other.location, 6.5)) {
                        sameResources.add(other);
                        return true;
                    } else {
                        return false;
                    }
                }
            }

            return this.type.equals(other.type) &&
                    this.location.equals(other.location) &&
                    this.subtype.equals(other.subtype);
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getLeft() {
            return left;
        }

        public void setLeft(String left) {
            this.left = left;
        }

        public String getRight() {
            return right;
        }

        public void setRight(String right) {
            this.right = right;
        }

        public BlockPos getLocation() {
            // 选择最近的一个位置返回
            Entity entity=MinecraftClient.getInstance().player;
            WynnResource nearest=this;
            double nearestDistance=entity.getBlockPos().getSquaredDistance(this.location);
            for (WynnResource res:sameResources){
                double dist=entity.getBlockPos().getSquaredDistance(res.location);
                if(dist<nearestDistance){
                    nearest=res;
                    nearestDistance=dist;

                }
            }
            return nearest.location;
        }

        public void setLocation(BlockPos location) {
            this.location = location;
        }

        public Vec3d getLookAt() {
            return lookAt;
        }

        public void setLookAt(Vec3d lookAt) {
            this.lookAt = lookAt;
        }

        public String getSubtype() {
            return subtype;
        }

        public void setSubtype(String subtype) {
            this.subtype = subtype;
        }
    }

    enum Subtype {
        Default,
    }
    private int tickCount = 0;
    @EventTarget
    public void onTick(ClientTickEvent e) {
        if (!isScanning) {
            return;
        }
        tickCount++;
        if (tickCount < 20) {
            return;
        }

        ClientWorld world = net.minecraft.client.MinecraftClient.getInstance().world;
        for (Entity entity : world.getEntities()) {
            WynnResource resource = filterResourceFromEntity(entity);
            if (resource != null) {
                resource.location = entity.getBlockPos();
                foundResources.add(resource);
            }
        }
        tickCount=0;

    }

    public WynnResource filterResourceFromEntity(Entity entity) {
        if(entity instanceof DisplayEntity.TextDisplayEntity){
            DisplayEntity.TextDisplayEntity textEntity=(DisplayEntity.TextDisplayEntity) entity;
            String name=textEntity.getText().getString();
            if(name.contains("Left-Click for")){
                WynnResource resource = parseResourceFromString(name);
                if(resource!=null){
                    resource.location=entity.getBlockPos();
                    resource.lookAt=entity.getPos();
                    for (WynnResource res:foundResources){
                        if(res.equals(resource)){
                            return null;
                        }
                    }
                    return resource;
                }
            }

        }
        return null;
    }
    private Set<WynnResource> foundResources=new HashSet<>();

    public List<Text> OverrideMessage() {
        final int pageSize = 8;
        List<WynnResource> resources = new ArrayList<>();
        resources.addAll(foundResources);
        List<Text> messages = new ArrayList<>();

        int total = foundResources.size();
        int totalPages = Math.max(1, (total + pageSize - 1) / pageSize);
        if (page < 1) page = 1;
        if (page > totalPages) page = totalPages;

// 标题与页码
        messages.add(Text.literal("Collected Resources").formatted(Formatting.YELLOW, Formatting.BOLD));
        messages.add(Text.literal("Page " + page + " / " + totalPages).formatted(Formatting.GRAY));

        if (total == 0) {
            messages.add(Text.literal("No resources found.").formatted(Formatting.GRAY, Formatting.ITALIC));
        } else {
            int start = (page - 1) * pageSize;
            int end = Math.min(start + pageSize, total);

            for (int i = start; i < end; i++) {
                WynnResource resource = resources.get(i);
                int x = resource.location.getX();
                int y = resource.location.getY();
                int z = resource.location.getZ();
                String coords = x + ", " + y + ", " + z;

                Formatting subtypeColor = getColorForType(resource.type);
                Formatting bracketColor = Formatting.DARK_GRAY;

                MutableText line = Text.literal("• ").formatted(Formatting.YELLOW);
                line.append(Text.literal("[").formatted(bracketColor));
                line.append(Text.literal(resource.subtype).formatted(subtypeColor, Formatting.BOLD));
                line.append(Text.literal("] ").formatted(bracketColor));

                line.append(Text.literal(resource.isAvailable ? "Available" : "Unavailable")
                        .formatted(resource.isAvailable ? Formatting.GREEN : Formatting.RED));

                line.append(Text.literal("  (" + coords + ")").formatted(Formatting.GRAY, Formatting.ITALIC));

                String hoverText = resource.subtype + "\nType: " + resource.type + "\nStatus: " +
                        (resource.isAvailable ? "Available" : "Unavailable") + "\nCoords: " + coords;
                line.styled(style -> style
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(hoverText)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/wgpath build " + x + " " + y + " " + z))
                );

                messages.add(line);
            }
        }

// 分隔
        messages.add(Text.literal(" "));

// 仅保留 Prev / Next 和页数显示
        MutableText nav = Text.literal("").formatted(Formatting.GRAY);

// Prev
        if (page > 1) {
            int prevPage = page - 1;
            nav.append(Text.literal(" [Prev] ").formatted(Formatting.DARK_GRAY, Formatting.BOLD).styled(s ->
                    s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngatherscan " + prevPage))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Previous page")))));
        } else {
            nav.append(Text.literal(" [Prev] ").formatted(Formatting.DARK_GRAY, Formatting.STRIKETHROUGH)); // 禁用样式
        }

// 中间页数显示
        nav.append(Text.literal("  Page ").formatted(Formatting.YELLOW));
        nav.append(Text.literal(String.valueOf(page)).formatted(Formatting.GREEN, Formatting.BOLD));
        nav.append(Text.literal(" / " + totalPages + "  ").formatted(Formatting.YELLOW));

// Next
        if (page < totalPages) {
            int nextPage = page + 1;
            nav.append(Text.literal(" [Next] ").formatted(Formatting.DARK_GRAY, Formatting.BOLD).styled(s ->
                    s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngatherscan " + nextPage))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Next page")))));
        } else {
            nav.append(Text.literal(" [Next] ").formatted(Formatting.DARK_GRAY, Formatting.STRIKETHROUGH)); // 禁用样式
        }

        messages.add(nav);

// 可选操作（保留）
        MutableText actions = Text.literal("Actions: ").formatted(Formatting.YELLOW, Formatting.BOLD);
        actions.append(Text.literal(" [Stop Scanning] ").formatted(Formatting.DARK_RED, Formatting.BOLD).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngatherscan stop"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Click to stop scanning")))));
        actions.append(Text.literal(" "));
        actions.append(Text.literal(" [Build All] ").formatted(Formatting.GREEN, Formatting.BOLD).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngatherscan build"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Build paths to all found resources")))));

        messages.add(actions);
        return messages;
    }
    int page=0;
    // helper: 根据 resource.type 返回颜色
    private Formatting getColorForType(String type) {

        if (type == null) return Formatting.GRAY;
        switch (type.toLowerCase()) {
            case "farming":
                return Formatting.YELLOW;      // 农业 -> 黄色
            case "woodcutting":
                return Formatting.GOLD;        // 伐木 -> 橙色 (用 GOLD 近似)
            case "fishing":
                return Formatting.AQUA;        // 捕鱼 -> 亮蓝
            case "mining":
                return Formatting.WHITE;       // 采矿 -> 白色
            default:
                return Formatting.LIGHT_PURPLE; // 其他类型用紫色（可自行修改）
        }
    }

    private boolean isScanning = false;

    private void startScanningTask() {
        // start scanning task here
        isScanning=true;
        foundResources.clear();
        ChatOverride.getInstance().removeMessageSet("task_manager");
        ChatOverride.getInstance().addOrUpdateMessageSet("scan",this::OverrideMessage);

    }
    private void stopScanningTask() {
        // stop scanning task here
        isScanning=false;
        ChatOverride.getInstance().removeMessageSet("scan");
    }

    @EventTarget
    public void onRegisterCommands(CommandRegisterEvent e){
        e.getDispatcher().register(

                ClientCommandManager.literal("wynngatherscan")
                        .executes(context -> {
                            startScanningTask();
                            return 1;
                        })
                        .then(ClientCommandManager.literal("stop")
                                .executes(context -> {
                                    stopScanningTask();
                                    return 1;
                                })

                        ).then(ClientCommandManager.argument("page", IntegerArgumentType.integer(1))
                                .executes(context -> {
                                    page = IntegerArgumentType.getInteger(context, "page");
                                    return 1;
                                })

                        ).then(ClientCommandManager.literal("build")
                                .executes(context -> {
                                    build();
                                    return 1;
                                })
                        )
        );
    }
    @EventTarget
    public void onWorldRender(WorldRenderEvent event){
        if(!isScanning){

            return;
        }

        MatrixStack matrices = event.getMatrixStack();
        for (WynnResource resource:foundResources){
            VertexConsumerProvider.Immediate immediate = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
            Text text=Text.of(resource.subtype);

            Vec3d vec3d=resource.getLocation().toCenterPos();
            matrices.push();
            Camera camera= MinecraftClient.getInstance().gameRenderer.getCamera();
            matrices.translate(-camera.getPos().getX(),-camera.getPos().getY(),-camera.getPos().getZ());
            matrices.translate(vec3d.x, vec3d.y + 0.5, vec3d.z);
            matrices.multiply(MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation());
            matrices.scale(0.05F, -0.05F, 0.05F);
            Matrix4f matrix4f = matrices.peek().getPositionMatrix();
            TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
            float f = -textRenderer.getWidth(text) / 2.0F;
            textRenderer.draw(
                    text, f, (float)0, Colors.WHITE, false, matrix4f, immediate, TextRenderer.TextLayerType.SEE_THROUGH, 0, LightmapTextureManager.applyEmission(0, 0));
            immediate.draw();
            matrices.pop();
        }
    }
    /**
     *
     * @param str
     * @return
     */
    private WynnResource parseResourceFromString(String str) {
        str=        str.replaceAll("§[A-Za-z0-9]","");
        String type = null; // Farming
        String subtype = null; // Wheat
        String minLevel = null; // 1
        boolean isAvailable = false;
        ArrayList<String> lines = new ArrayList<>();

        lines.addAll(List.of(str.split("\n")));
        if(lines.size()<2){
            return null;
        }
        type = lines.get(1).substring(3, lines.get(1).indexOf("Lv.")).trim();
        subtype = lines.get(0).trim();
        if (lines.get(1).contains("Min: ")) {
            minLevel = lines.get(1).split("Min: ")[1].trim();
        }
        isAvailable = lines.get(1).contains("✔");
        String left = null;
        String right = null;
        if (lines.size() >= 3) {
            left = lines.get(3).replace("Left-Click for", "").trim();
            right= lines.get(4).replace("Right-Click for","").trim();

        }
        WynnResource resource = new WynnResource();
        // remove all §* formatting codes from type
        resource.type = type;
        resource.left = left;
        resource.right = right;
        resource.isAvailable = isAvailable;
        resource.minLevel = minLevel != null ? Integer.parseInt(minLevel) : 0;
        resource.subtype = subtype;
        return resource;
    }

    /**
     * Pre-process all of found resources and push to task processor
     */
    public void build(){
        TaskManager.getInstance().buildTasksFromResources(foundResources);
        this.foundResources.clear();
        isScanning=false;
        ChatOverride.getInstance().removeMessageSet("scan");
    }
}
