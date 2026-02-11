package wynngathering.client;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Colors;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wynngathering.event.EventManager;
import wynngathering.event.EventTarget;
import wynngathering.event.events.ClientTickEvent;
import wynngathering.event.events.CommandRegisterEvent;
import wynngathering.event.events.GameMessageEvent;
import wynngathering.event.events.WorldRenderEvent;
import wynngathering.rotation.ClientRotation;
import wynngathering.utils.RenderUtilsV2;
import wynngathering.utils.RotationUtils;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class TaskManager {
    public static Map<String,ITaskSelector> selectors = new HashMap<>();
    static {
        selectors.put("Default", ITaskSelector::directSelectNextTask);
    }
    public static String currentSelector="Default";
    private static final Logger log = LoggerFactory.getLogger(TaskManager.class);

    public static class GatheringTask{


        private final ResourceScanner.WynnResource resource;
        private String id;
        private final double x;
        private final double y;
        private final double z;
        private transient long cooldownEndTime; // 冷却结束的时间戳，0表示可用
        private transient Vec3d lookAt;
        private transient boolean gathering;
        // 进度
        private transient double gatheringProgress;
        /**
         * right 1 or left 0
         */
        private int clickType;

        public GatheringTask(ResourceScanner.WynnResource resource){
            this.x=resource.getLocation().getX();
            this.y=resource.getLocation().getY()-1;
            this.z=resource.getLocation().getZ();
            this.resource=resource;
            this.clickType=0;
            this.lookAt=resource.getLookAt();
        }

        public void toggleClickType(){
            this.clickType = this.clickType == 0 ? 1 : 0;
        }
        public String getClickTypeDisplay(){
            return this.clickType==0? resource.left : resource.right;
        }

        public boolean isGathering() {
            return gathering;
        }

        public void setGathering(boolean gathering) {
            this.gathering = gathering;
        }

        public ResourceScanner.WynnResource getResource(){
            return resource;
        }

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        public double getZ() {
            return z;
        }

        public long getCooldownEndTime() {
            if(isOnCooldown()){
                return cooldownEndTime-System.currentTimeMillis();
            }
            return 0;
        }

        public Vec3d getLookAt() {
            if(lookAt==null){
                lookAt=new Vec3d(x+0.5,y-1.2,z+0.5);
            }
            return lookAt;
        }

        public boolean isOnCooldown(){
            return System.currentTimeMillis()<cooldownEndTime;
        }
        public void resetCooldown(){
            this.cooldownEndTime=System.currentTimeMillis()+DebugData.cooldown;
        }
        public String generateId(){
            if(id==null){
                id=(resource.getSubtype() + (int)x + (int)y + "_" + (int)z).replace(" ","_");
            }
            return id;
        }

        public void setLookAt(Vec3d lookAt) {
            this.lookAt = lookAt;
        }

        public long getRemainingCooldownMillis() {
            long remaining = cooldownEndTime - System.currentTimeMillis();
            return Math.max(0, remaining);
        }

        public String getRemainingCooldownSecondsString() {
            long remainingMillis = getRemainingCooldownMillis();
            double seconds = remainingMillis / 1000.0;
            return String.format("%.1fs", seconds);
        }
    }
    private static final Map<String, GatheringTask> tasks = new ConcurrentHashMap<>();
    private static final List<GatheringTask> removedTasks = Collections.synchronizedList(new ArrayList<>());
    private static TaskManager instance;
    private static Processor processor;

    public int hp;
    public int max_hp;
    public int mana;
    public int max_mana;
    public TaskManager(){
        ServerMessageEvents.GAME_MESSAGE.register(this::onMessage);

    }

    private void onMessage(MinecraftServer minecraftServer, Text text, boolean b) {
        String raw=text.getString();
        System.out.println(raw);
    }

    public static TaskManager getInstance(){
        if(instance == null) instance = new TaskManager();
        return instance;
    }

    // 分页设置
    private static int currentPage = 1;

    public void buildTasksFromResources(Collection<ResourceScanner.WynnResource> resources){
        tasks.clear();
        removedTasks.clear();
        resources.forEach(r->{
            GatheringTask task = new GatheringTask(r);
            tasks.put(task.generateId(),task);
        });
        if (processor != null) processor.updateTasks();
        refreshMessages();
    }

    private List<Text> summary() {
        List<Text> messages = new ArrayList<>();
        final int pageSize = 8;
        List<GatheringTask> list = tasks.values().stream()
                .sorted(Comparator.comparing((GatheringTask t) -> t.getResource().getSubtype())
                        .thenComparingDouble(GatheringTask::getX)
                        .thenComparingDouble(GatheringTask::getY)
                        .thenComparingDouble(GatheringTask::getZ))
                .toList();

        int total = list.size();
        int totalPages = Math.max(1, (total + pageSize - 1) / pageSize);
        if (currentPage < 1) currentPage = 1;
        if (currentPage > totalPages) currentPage = totalPages;

        messages.add(Text.literal("Gathering Tasks").formatted(Formatting.YELLOW, Formatting.BOLD));
        messages.add(Text.literal("Page " + currentPage + " / " + totalPages).formatted(Formatting.GRAY));
        messages.add(Text.literal("────────────────────────").formatted(Formatting.DARK_GRAY));

        if (total == 0) {
            messages.add(Text.literal("No tasks.").formatted(Formatting.GRAY, Formatting.ITALIC));
        } else {
            int start = (currentPage - 1) * pageSize;
            int end = Math.min(start + pageSize, total);
            for (int i = start; i < end; i++) {
                GatheringTask t = list.get(i);
                ResourceScanner.WynnResource r = t.getResource();
                String coords = ((int)t.getX()) + ", " + ((int)t.getY()) + ", " + ((int)t.getZ());
                String id = t.generateId();

                Formatting subtypeColor = getColorForType(r.getType());
                Formatting bracketColor = Formatting.DARK_GRAY;

                MutableText line = Text.literal((i - start + 1) + ". ").formatted(Formatting.YELLOW); // 显示当前页内序号 1..8

                line.append(Text.literal("[").formatted(bracketColor));
                line.append(Text.literal(r.getSubtype()).formatted(subtypeColor, Formatting.BOLD));
                line.append(Text.literal("] ").formatted(bracketColor));

                line.append(Text.literal(r.getAvailable() ? "Available" : "Unavailable")
                        .formatted(r.getAvailable() ? Formatting.GREEN : Formatting.RED));

                line.append(Text.literal("  (" + coords + ")").formatted(Formatting.GRAY, Formatting.ITALIC));

                String hover = r.getSubtype() + "\nType: " + r.getType() + "\nStatus: "+

                        (r.getAvailable() ? "Available" : "Unavailable") + "\nCoords: " + coords + "\nID: " + id; line.styled(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(hover))));

                // Click Type Button
                String clickTypeStr = t.getClickTypeDisplay();
                Formatting clickColor = t.clickType == 0 ? Formatting.GREEN : Formatting.AQUA;
                line.append(Text.literal(" "));
                line.append(Text.literal("[" + clickTypeStr + "]").formatted(clickColor, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask toggleclick " + id))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Toggle Click Type (Left/Right)")))));

                line.append(Text.literal(" "));
                line.append(Text.literal("[Delete]").formatted(Formatting.DARK_RED, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask delete " + id))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Delete this task")))));

                messages.add(line);
            }
        }

        messages.add(Text.literal(" "));

        MutableText nav = Text.literal("").formatted(Formatting.GRAY);

        if (currentPage > 1) {
            int prev = currentPage - 1;
            nav.append(Text.literal(" [Prev] ").formatted(Formatting.DARK_GRAY, Formatting.BOLD).styled(s ->
                    s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask page " + prev))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Previous page")))));
        } else {
            nav.append(Text.literal(" [Prev] ").formatted(Formatting.DARK_GRAY, Formatting.STRIKETHROUGH));
        }

        nav.append(Text.literal("  Page ").formatted(Formatting.YELLOW));
        nav.append(Text.literal(String.valueOf(currentPage)).formatted(Formatting.GREEN, Formatting.BOLD));
        nav.append(Text.literal(" / " + totalPages + "  ").formatted(Formatting.YELLOW));

        if (currentPage < totalPages) {
            int next = currentPage + 1;
            nav.append(Text.literal(" [Next] ").formatted(Formatting.DARK_GRAY, Formatting.BOLD).styled(s ->
                    s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask page " + next))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Next page")))));
        } else {
            nav.append(Text.literal(" [Next] ").formatted(Formatting.DARK_GRAY, Formatting.STRIKETHROUGH));
        }

        messages.add(nav);
        MutableText actions = Text.literal("Actions:").formatted(Formatting.YELLOW, Formatting.BOLD);
        if(!removedTasks.isEmpty()){
            actions.append(Text.literal(" [Undo Delete]").formatted(Formatting.GREEN, Formatting.BOLD).styled(s ->
                    s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask undo"))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Undo last delete")))));
        }
        actions.append(Text.literal(" [Save as a file]").formatted(Formatting.YELLOW, Formatting.BOLD).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask save"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Save tasks to a file, please input file name in chat")))));
        // start task button
        actions.append(Text.literal(" [Start Tasks]").formatted(Formatting.AQUA, Formatting.BOLD).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask start"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Start executing gathering tasks")))));
        actions.append(Text.literal("\nTest: ").formatted(Formatting.GRAY));
        actions.append(Text.literal("[Left]").formatted(Formatting.LIGHT_PURPLE).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask test_click L"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Test Left Click")))));
        actions.append(Text.literal(" "));
        actions.append(Text.literal("[Right]").formatted(Formatting.LIGHT_PURPLE).styled(s ->
                s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask test_click R"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Test Right Click")))));

        messages.add(actions);
        return messages;
    }

    @EventTarget
    public void onCommandRegister(CommandRegisterEvent event){
// register client-side command: /wynngathertask [page ] | delete
        event.getDispatcher().register(ClientCommandManager.literal("wynngathertask")
                .executes(ctx -> {
                    setPage(1);
                    return 1;
                })
                // 撤销上次删除
                .then(ClientCommandManager.literal("undo")
                        .executes(ctx -> {
                            if (!removedTasks.isEmpty()) {
                                GatheringTask restored = removedTasks.remove(removedTasks.size() - 1);
                                tasks.put(restored.generateId(), restored);
                                if (processor != null) processor.updateTasks();
                                showClientMessage(Text.literal("Restored task: " + restored.generateId()).formatted(Formatting.GREEN));
                            } else {
                                showClientMessage(Text.literal("No tasks to restore.").formatted(Formatting.RED));
                            }
                            return 1;
                        }))
                .then(ClientCommandManager.literal("page")
                        .then(ClientCommandManager.argument("page", IntegerArgumentType.integer(1))
                                .executes(ctx -> {
                                    int p = IntegerArgumentType.getInteger(ctx, "page");
                                    setPage(p);
                                    return 1;
                                })))
                .then(ClientCommandManager.literal("delete")
                        .then(ClientCommandManager.argument("id", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "id");
                                    boolean ok = deleteTaskById(id);
                                    if (ok) {
                                        showClientMessage(Text.literal("Deleted task: " + id).formatted(Formatting.GREEN));
                                    } else {
                                        showClientMessage(Text.literal("Task not found: " + id).formatted(Formatting.RED));
                                    }
                                    return 1;
                                })))
                .then(ClientCommandManager.literal("toggleclick")
                        .then(ClientCommandManager.argument("id", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "id");
                                    toggleTaskClickType(id);
                                    return 1;
                                })))
                .then(ClientCommandManager.literal("start")
                        .executes(ctx -> {
                            processor = new Processor(new ArrayList<>(tasks.values()));
                            // Config baritone once on start
                            processor.configBaritone();
                            ChatOverride.getInstance().removeMessageSet("task_manager");
                            ChatOverride.getInstance().addOrUpdateMessageSet("task_processor", processor::summary);
                            EventManager.register(processor);
                            showClientMessage(Text.literal("Task processor started.").formatted(Formatting.GREEN));
                            return 1;
                        }))
                .then(ClientCommandManager.literal("stop")
                        .executes(ctx -> {
                            if (processor != null) {
                                EventManager.unregister(processor);
                                ChatOverride.getInstance().removeMessageSet("task_processor");
                                showClientMessage(Text.literal("Task processor stopped.").formatted(Formatting.GREEN));
                            } else {
                                showClientMessage(Text.literal("Task processor is not running.").formatted(Formatting.RED));
                            }
                            return 1;
                        }))
                .then(ClientCommandManager.literal("pause")
                        .executes(ctx -> {
                            if (processor != null) {
                                processor.status= Processor.Status.PAUSED;
                                showClientMessage(Text.literal("Task processor paused.").formatted(Formatting.YELLOW));
                                if(processor.currentTask!=null){
                                    PlayerController.getInstance().keepRightClicking(-1);
                                    PlayerController.getInstance().keepLeftClicking(-1);
                                    processor.currentTask.gathering=false;
                                    processor.currentTask.gatheringProgress=0;
                                }

                            } else {
                                showClientMessage(Text.literal("Task processor is not running.").formatted(Formatting.RED));
                            }
                            return 1;
                        }))
                .then(ClientCommandManager.literal("resume")
                        .executes(ctx -> {
                                    if (processor != null) {
                                        processor.status= Processor.Status.IDLE;
                                        if(processor.currentTask!=null){
                                            PlayerController.getInstance().keepRightClicking(-1);
                                            PlayerController.getInstance().keepLeftClicking(-1);
                                            processor.currentTask.gathering=false;
                                            processor.currentTask.gatheringProgress=0;
                                        }
                                        showClientMessage(Text.literal("Task processor resumed.").formatted(Formatting.GREEN));
                                    } else {
                                        showClientMessage(Text.literal("Task processor is not running.").formatted(Formatting.RED));
                                    }
                                    return 1;
                                }
                        ))
                .then(ClientCommandManager.literal("test_click")
                        .executes(
                                ctx -> {
                                    PlayerController.getInstance().keepRightClicking(-1);
                                    PlayerController.getInstance().keepLeftClicking(-1);
                                    return 1;
                                }
                        )
                        .then(ClientCommandManager.argument("type",StringArgumentType.greedyString()).executes(
                                ctx -> {
                                    String type=StringArgumentType.getString(ctx,"type");
                                    if(type.equals("R")){
                                        PlayerController.getInstance().keepRightClicking(5);
                                    }
                                    if(type.equals("L")){
                                        PlayerController.getInstance().keepLeftClicking(5);
                                    }
                                    return 1;
                                }
                        )))

                .then(ClientCommandManager.literal("setdrop")      .executes(ctx -> {
                    if (processor != null) {
                        ClientPlayerEntity player = MinecraftClient.getInstance().player;
                        if (player != null) {
                            processor.drop_spot = player.getBlockPos();
                            showClientMessage(Text.literal("Set drop spot to: " + processor.drop_spot).formatted(Formatting.GREEN));
                        } else {
                            showClientMessage(Text.literal("Player not found.").formatted(Formatting.RED));
                        }
                    } else {
                        showClientMessage(Text.literal("Task processor is not running.").formatted(Formatting.RED));
                    }
                    return 1;
                }))

        )

        ;

    }


    private boolean deleteTaskById(String id) {
        if (id == null) return false;
        GatheringTask gatheringTask;
        if ((gatheringTask=tasks.remove(id) )!= null) {
            removedTasks.add(gatheringTask);
            if (processor != null) processor.updateTasks();
            return true;
        }

        return false;
    }

    private void toggleTaskClickType(String id) {
        GatheringTask task = tasks.get(id);
        if (task != null) {
            task.toggleClickType();
            refreshMessages();
            showClientMessage(Text.literal("Toggled click type for task: " + id).formatted(Formatting.GREEN));
        } else {
            showClientMessage(Text.literal("Task not found: " + id).formatted(Formatting.RED));
        }
    }

    private void setPage(int p) {
        currentPage = Math.max(1, p);
    }

    private void refreshMessages() {
        ChatOverride.getInstance().addOrUpdateMessageSet("task_manager", this::summary);
    }

    private void showClientMessage(Text t) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.inGameHud != null && mc.inGameHud.getChatHud() != null) {
            mc.inGameHud.getChatHud().addMessage(t);
        }
    }

    // 颜色映射（和你之前的约定一致）
    private Formatting getColorForType(String type) {
        if (type == null) return Formatting.GRAY;
        return switch (type.toLowerCase()) {
            case "farming" -> Formatting.YELLOW;
            case "woodcutting" -> Formatting.GOLD;
            case "fishing" -> Formatting.AQUA;
            case "mining" -> Formatting.WHITE;
            default -> Formatting.LIGHT_PURPLE;
        };
    }


    /**
     * Tasks processor
     */
    private static class Processor{
        private enum Status{
            IDLE, // 空闲   currentTask==null
            MOVING, // 移动中  currentTask!=null && player not at target
            GATHERING, // 采集中 currentTask!=null && player at target
            PAUSED, // 暂停
            CLEAR_DANGER // 清理危险
        }

        private Status status=Status.IDLE;
        /**
         * 物品掉落点 需要由用户设置 将备用的采集工具丢弃在这里
         */
        @SuppressWarnings("unused")
        public BlockPos drop_spot;
        /**
         * 已丢弃的工具数量
         */
        @SuppressWarnings("unused")
        public int dropped_tool_count=0;

        /**
         * 每3分钟重新捡起一次工具 3*20*60=3600 tick
         */
        @SuppressWarnings("unused")
        public int time_since_last_tool_drop=0;

        public int potion_slot;

        @SuppressWarnings("unused")
        public int weapon_slot;


        protected DisplayEntity.TextDisplayEntity recordedEntity;
        private final List<GatheringTask> taskList;
        private List<Entity> mobs;
        private final Map<BlockPos, GatheringTask> taskMap = new HashMap<>();
        private GatheringTask currentTask;
        public Processor(Collection<GatheringTask> tasks) {
            taskList=new ArrayList<>();
            updateTasksInternal(tasks);
        }

        public void updateTasks() {
            updateTasksInternal(TaskManager.tasks.values());
        }

        private void updateTasksInternal(Collection<GatheringTask> tasks) {
            taskList.clear();
            taskList.addAll(tasks);
            taskMap.clear();
            for (GatheringTask t : taskList) {
                if (t.getResource() != null) {
                    taskMap.put(t.getResource().getLocation(), t);
                }
            }
        }

        int tickCount=0;
        private int tool_durability_left=1000;
        // 危险程度
        private final Danger danger=new Danger();
        private long lastMobSeenTime = 0;

        private int bestToolIndex=-1;

        @EventTarget
        public void onMessage(GameMessageEvent e){
            System.out.println(e.getRaw().getString());
        }


        @EventTarget
        public void onTick(ClientTickEvent e) {
            tickCount++;
            if (tickCount < 3) {
                return;
            }
            this.potion_slot = findPotionSlot();

            if(currentTask==null){
                currentTask=findBestTask();
                return;
            }
            // re-validate current task
            if (!taskList.contains(currentTask)) {
                currentTask = null;
                return;
            }

            processDanger();
            clearDangerIfNeeded();
            if(this.status== Status.CLEAR_DANGER){
                currentTask.gathering=false;
                currentTask.gatheringProgress=0;
                return;
            }

            ClientWorld world = net.minecraft.client.MinecraftClient.getInstance().world;
            if (world == null) return;

            // Optimize: Only iterate entities if we strictly need to update cooldowns or check recorded entity
            // However, we rely on entity updates for cooldown resets.
            for (net.minecraft.entity.Entity entity : world.getEntities()) {
                filterAndUpdateCooldown(entity);

                if(recordedEntity!=null) {
                    if (entity instanceof DisplayEntity.TextDisplayEntity) {
                        // Using explicit block pos check with slight tolerance or precise match depending on logic
                        if (entity.getBlockPos().getX() == recordedEntity.getBlockPos().getX()  &&
                                entity.getBlockPos().getZ() == recordedEntity.getBlockPos().getZ()
                        ) {

                            String raw = ((DisplayEntity.TextDisplayEntity) entity).getText().getString();
//                            System.out.println(raw);
                            if (raw.startsWith("§7")) {
                                try {
                                    int time = Integer.parseInt(raw.substring(2, raw.length() - 1)) * 1000;
                                    if (time > 50000) {
                                        DebugData.cooldown = 60000;
                                    } else {
                                        DebugData.cooldown = 30000;
                                    }
                                    recordedEntity = null;
                                } catch (NumberFormatException ignored) {}
                            }
                        }

                    }

                }            }
            if(this.status== Status.PAUSED){
                PlayerController.getInstance().keepLeftClicking(-1);
                PlayerController.getInstance().keepRightClicking(-1);
                return;
            }
            if(this.status==Status.GATHERING|| this.status==Status.MOVING||this.status==Status.IDLE){
                updateBestTool();
                // Check if reached
                if(currentTask==null){
                    this.status= Status.IDLE;
                    return;
                }
                double distSq = MinecraftClient.getInstance().player.getPos().squaredDistanceTo(currentTask.getX()+0.5, currentTask.getY(), currentTask.getZ()+0.5);
                if(distSq<1.5*1.5){
                    this.status= Status.GATHERING;
                    processGatheringTask(currentTask);
                }else{
                    this.status= Status.MOVING;
                    processTravelToTask(currentTask);
                }
                tickCount=0;
                return;
            }
            processTravelToTask(currentTask);



            tickCount=0;

        }

        private void clearDangerIfNeeded() {
            Danger d=this.danger;
            if(d.getDangerLevel()>=4){
                if(nearestMob!=null){
                    this.status= Status.CLEAR_DANGER;
                    ClientRotation.getInstance().clientLook(RotationUtils.toRotation(nearestMob.getPos().add(0,-2,0).subtract(MinecraftClient.getInstance().player.getPos())),100,()->{});
                    PlayerController.getInstance().keepLeftClicking(5);
                    MinecraftClient.getInstance().player.getInventory().selectedSlot=weapon_slot;
                }else {
                    PlayerController.getInstance().keepLeftClicking(-1);
                    this.status= Status.IDLE;
                }
            }else {
                if(this.status== Status.CLEAR_DANGER&&nearestMob==null){
                    this.status= Status.IDLE;

                }

            }
        }

        private static final Pattern PATTERN_XP = Pattern.compile(
                "^\\+\\d+\\s+[^\\r\\n]+?\\s+XP\\s*\\[\\s*[^]\\r\\n]*\\s*]$",
                Pattern.CASE_INSENSITIVE
        );
        public void filterAndUpdateCooldown(net.minecraft.entity.Entity entity) {
            // Optimization: Fast type check
            if (!(entity instanceof DisplayEntity.TextDisplayEntity textEntity)) {
                return;
            }

            // Optimization: Fast distance check (e.g., within 16 blocks)
            if (entity.squaredDistanceTo(MinecraftClient.getInstance().player) > 256.0) {
                return;
            }

            // Optimization: Lookup task by position first
            GatheringTask task = taskMap.get(entity.getBlockPos());
            if (task == null || task.isOnCooldown()) {
                // If it's not a known task pos or already on cooldown, we typically don't care
                // UNLESS it's a new cooldown for a task we thought was ready?
                // But if map.get returns null, it's not our task.
                if (task == null) return;
            }
            if(textEntity.getText().getString().contains("Min:")){
                task.gathering=false;
                task.gatheringProgress=0;
                PlayerController.getInstance().keepLeftClicking(-1);
                PlayerController.getInstance().keepRightClicking(-1);
            }
            String rawText = textEntity.getText().getString();

            // Optimization: Quick fail on strings without indicators

            if (!rawText.contains("+") && !rawText.contains("[x2]") && !rawText.contains("[x3]") && !rawText.contains("[|||") && !rawText.contains("XP")) {
                return;
            }

            String name = rawText.replaceAll("§[A-Za-z0-9]", "");

            boolean flag = name.contains("[|||");

            if (name.startsWith("+") || name.startsWith("[x2]") || name.startsWith("[x3]") || flag) {
                name = name.replace("[x2] ", "");
                name = name.replace("[x3] ", "");
                if (PATTERN_XP.matcher(name).matches() || flag) {
                    if (flag) {
                        if (currentTask != null && currentTask.equals(task)) {
                            currentTask.gathering = true;
                            Text t= textEntity.getText().getSiblings().getLast();
                            if (t.getSiblings().size() >= 2) {
                                try {
                                    int count = t.getSiblings().get(t.getSiblings().size() - 2).getSiblings().getLast().getString().length();
                                    double v = 1 - (count * 1.0 / rawText.length()); // This logic is approximate
                                    if (currentTask.gatheringProgress < v) {
                                        if (!t.getStyle().getColor().getName().equals("dark_green")) {
                                            currentTask.gatheringProgress = v;
                                        } else {
                                            currentTask.gatheringProgress = 0.9;
                                        }
                                    }
                                } catch (Exception ignored) {}
                            }
                        }
                    } else {
                        if(!task.isOnCooldown()) {
                            task.resetCooldown();
                        }
                        if (currentTask != null && currentTask.equals(task)) {
                            currentTask.gathering = false;
                            currentTask.gatheringProgress = 0;
                            currentTask = null; // force select new task
                            PlayerController.getInstance().keepLeftClicking(-1);
                            PlayerController.getInstance().keepRightClicking(-1);
                            recordedEntity= textEntity;
                        }
                    }
                }
            }
        }

        private int findPotionSlot() {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return -1;
            for(int i = 0; i < 9; i++) { // Hotbar first? Or inventory?
                ItemStack stack = player.getInventory().getStack(i);
                if(stack.isEmpty()) continue;
                String name = stack.getName().getString();
                // Wynncraft potions often have "Potion" in name or specific NBT
                if(name.contains("Potion") || name.contains("Health")) {
                    return i;
                }
                // Check lore if needed
                if (stack.getComponents().contains(DataComponentTypes.LORE)) {
                    List<Text> lore = stack.getComponents().get(DataComponentTypes.LORE).lines();
                    for(Text line : lore) {
                        if (line.getString().contains("Health Potion")) return i;
                    }
                }
            }
            return -1;
        }

        private List<Text> summary(){
            List<Text> lines = new ArrayList<>();

// 标题
            lines.add(Text.literal("Task Processor").formatted(Formatting.YELLOW, Formatting.BOLD));
            lines.add(Text.literal("────────────────────────").formatted(Formatting.DARK_GRAY));

            if (taskList == null || taskList.isEmpty()) {
                lines.add(Text.literal("- No tasks").formatted(Formatting.GRAY, Formatting.ITALIC));
            } else {
// 按剩余冷却升序排序（剩余越小越靠前）
                List<GatheringTask> sorted = new ArrayList<>(taskList);
                sorted.sort(Comparator.comparingInt(a -> a.getResource().getType().charAt(0)));

//                for (GatheringTask t : sorted) {
//                    ResourceScanner.WynnResource r = t.getResource();
//                    int x = (int) t.getX();
//                    int y = (int) t.getY();
//                    int z = (int) t.getZ();
//                    String coords = x + "," + y + "," + z;
//
//// cooldown 字符串
//                    String cdStr = t.getRemainingCooldownSecondsString(); // e.g. "0.0s" or "1.2s"
//
//// 类型颜色
//                    Formatting typeColor = getColorForType(r.getType());
//
//                    MutableText line = Text.literal("- ").formatted(Formatting.GRAY);
//// subtype + coords
//                    line.append(Text.literal(r.getSubtype()).formatted(typeColor, Formatting.BOLD));
//                    line.append(Text.literal(" (" + coords + ")").formatted(Formatting.DARK_GRAY));
//// cooldown
//
//                    String clickTypeStr = t.getClickTypeDisplay();
//                    Formatting clickColor = t.clickType == 0 ? Formatting.GREEN : Formatting.AQUA;
//                    line.append(Text.literal(" "));
//                    line.append(Text.literal("[" + clickTypeStr + "]").formatted(clickColor, Formatting.BOLD));
//                    line.append(Text.literal(" [cd: ").formatted(Formatting.GRAY));
//// 如果为 0 则绿色可用
//
//
//                    if (t.getCooldownEndTime() == 0) {
//                        line.append(Text.literal("OK").formatted(Formatting.GREEN, Formatting.BOLD));
//                    } else {
//                        line.append(Text.literal(cdStr).formatted(Formatting.RED));
//                    }
//                    line.append(Text.literal("]").formatted(Formatting.GRAY));
//// type 标签
//// 悬停显示更多信息 & 点击快速构建路径
//                    String hover = r.getSubtype() + "\nType: " + r.getType() + "\nStatus: "+
//
//                            (r.getAvailable() ? "Available" : "Unavailable") + "\nCoords: " + coords+"\nCooldown: " + cdStr; line.styled(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(hover))) .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wgpath build " + x + " " + y + " " + z)));
//                    lines.add(line);
//                }
            }

// 空行分隔
            MutableText btset1= Text.literal("");
            btset1.append(Text.literal("Item Drop Spot:").formatted(Formatting.GRAY))
                    .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask setdrop"))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Set current location as drop spot"))));
            if(this.drop_spot!=null){
                btset1.append(Text.literal(" "+this.drop_spot.getX()+","+this.drop_spot.getY()+","+this.drop_spot.getZ()+"").withColor(new Color(255, 187, 85,223).getRGB()));

            }else {
                btset1.append(Text.literal(" Not Set ").formatted(Formatting.RED));
            }
            lines.add(btset1);
            lines.add(Text.literal(" "));

//            MinecraftClient.getInstance().player.dropSelectedItem()
// current task 显示
            MutableText c= Text.literal("- Current task ").formatted(Formatting.GRAY);
            c.append(Text.of("["));
            c.append(Text.literal(DebugData.cooldown/1000+"").formatted(DebugData.cooldown==30000?Formatting.AQUA:Formatting.GRAY));
            c.append(Text.of("s]"));
            // 根据danger_level 0 - 5 显示不同颜色
            Formatting dangerColor = switch (danger.getDangerLevel()) {
                case 1 -> Formatting.YELLOW;
                case 2 -> Formatting.GOLD;
                case 3 -> Formatting.RED;
                case 4, 5 -> Formatting.DARK_RED;
                default -> Formatting.GREEN;
            };

            String dangerText = "Low Health: " + danger.isLowHealth() + "\n" +
                    "Mob Nearby: " + danger.isHasMobNearby() + "\n" +
                    "Attacked: " + danger.isBeAttacked() + "\n" +
                    "Interrupted: " + danger.isBeInterrupted();

            c.append(" [");
            c.append(Text.literal(danger.getDangerLevel()+"").formatted(dangerColor)
                    .styled(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(dangerText)))));
            c.append("]");

            c.append(" [");
            String icon=null;
            if(this.status== Status.IDLE)icon="⏳";
            if(this.status== Status.MOVING)icon="🦵";
            if(this.status== Status.GATHERING)icon="🪓";
            if(this.status== Status.CLEAR_DANGER)icon="🗡";
            if(this.status== Status.PAUSED)icon="⏸";

            Formatting statusColor= Formatting.GRAY;
            if(this.status== Status.GATHERING)statusColor= Formatting.GREEN;
            if(this.status== Status.MOVING)statusColor= Formatting.AQUA;
            if(this.status== Status.CLEAR_DANGER)statusColor= Formatting.RED;
            if (this.status== Status.PAUSED)statusColor= Formatting.YELLOW;

            c.append(Text.literal(icon).formatted(statusColor)
                    .styled(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Status: " + this.status)))));

            c.append("]");

            if (bestToolIndex != -1) {
                c.append(" Tool: ");
                ClientPlayerEntity player = MinecraftClient.getInstance().player;
                String toolName = "Unknown";
                if (player != null) {
                    toolName = player.getInventory().getStack(bestToolIndex).getName().getString();
                }
                c.append(Text.literal(toolName).formatted(Formatting.GOLD));
                c.append(Text.literal(" (" + tool_durability_left + ")").formatted(Formatting.GRAY));
            }

            lines.add(c);
            GatheringTask current = currentTask;
            if (current == null) {
                lines.add(Text.literal("  None").formatted(Formatting.DARK_GRAY, Formatting.ITALIC));
            } else {
                ResourceScanner.WynnResource r = current.getResource();
                int x = (int) current.getX();
                int y = (int) current.getY();
                int z = (int) current.getZ();
                String coords = x + "," + y + "," + z;
                String cdStr = current.getRemainingCooldownSecondsString(); // e.g. "0.0s" or "1.2s"
                MutableText cur = Text.literal("  ").formatted(Formatting.GRAY);
                cur.append(Text.literal(r.getSubtype()).formatted(getColorForType(r.getType()), Formatting.BOLD));
                cur.append(Text.literal(" (" + coords + ")").formatted(Formatting.DARK_GRAY));


                String clickTypeStr = current.getClickTypeDisplay();
                Formatting clickColor = current.clickType == 0 ? Formatting.GREEN : Formatting.AQUA;
                cur.append(Text.literal(" "));
                cur.append(Text.literal("[" + clickTypeStr + "]").formatted(clickColor, Formatting.BOLD));
                cur.append(Text.literal(" "));
//                currentTask.gathering

                if(currentTask!=null&& currentTask.gathering){
                    cur .append(Text.literal(" "));
                    cur .append(Text.literal("[" + "Gathering " +(int)(currentTask.gatheringProgress*100)+ "%]").formatted(Formatting.YELLOW, Formatting.BOLD));
                    cur.append(Text.literal(" "));
                }
// hover & click
                String hover = r.getSubtype() + "\nType: " + r.getType() + "\nCoords: " + coords + "\nCooldown: " + cdStr;
                cur.styled(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(hover)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wgpath build " + x + " " + y + " " + z)));

                lines.add(cur);
            }

// Actions
            MutableText actions = Text.literal("Action: ").formatted(Formatting.YELLOW);
            if(status== Status.PAUSED){
                actions.append(Text.literal(" [Resume] ").formatted(Formatting.GREEN, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask resume"))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Resume processor")))));
            }else {
                actions.append(Text.literal(" [Pause] ").formatted(Formatting.AQUA, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask pause"))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Pause processor")))));
            }
            actions.append(Text.literal(" "));
            actions.append(Text.literal(" [Stop] ").formatted(Formatting.DARK_RED, Formatting.BOLD)
                    .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wynngathertask stop"))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Stop processor")))));

            lines.add(actions);

            return lines;
        }

        private Formatting getColorForType(String type) {
            if (type == null) return Formatting.GRAY;
            return switch (type.toLowerCase()) {
                case "farming" -> Formatting.YELLOW;
                case "woodcutting" -> Formatting.GOLD;
                case "fishing" -> Formatting.AQUA;
                case "mining" -> Formatting.WHITE;
                default -> Formatting.LIGHT_PURPLE;
            };
        }

        private GatheringTask findBestTask(){
            ClientPlayerEntity entity= MinecraftClient.getInstance().player;
            assert entity != null;
            return DebugData.bestTask=TaskManager.selectors.get(TaskManager.currentSelector).selectNextTask(entity.getX(),entity.getY(),entity.getZ(),taskList,null);
        }

        @EventTarget
        public void onWorldRender(WorldRenderEvent event){
            if(currentTask==null)return;
            MatrixStack matrices=event.getMatrixStack();
            VertexConsumerProvider.Immediate immediate = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
            // Event listener required
            RenderSystem.disableDepthTest();
            float tickDelta = event.getTickDelta();
            // 算一下渲染的眼睛位置
            Vec3d realEyePos = MinecraftClient.getInstance().gameRenderer.getCamera().getPos().add(0,0.1,0);
            Text text1=Text.of(String.format("%.2f",currentTask.lookAt.subtract(MinecraftClient.getInstance().getCameraEntity().getEyePos()).length())+"");
            Vec3d vec3d1=currentTask.lookAt.add(MinecraftClient.getInstance().getCameraEntity().getEyePos()).multiply(1/2.0);
            matrices.push();
            Camera camera= MinecraftClient.getInstance().gameRenderer.getCamera();
            matrices.translate(-camera.getPos().getX(),-camera.getPos().getY(),-camera.getPos().getZ());
            matrices.translate(vec3d1.x, vec3d1.y , vec3d1.z);
            matrices.multiply(MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation());
            matrices.scale(0.02F, -0.02F, 0.02F);
            Matrix4f matrix4f1 = matrices.peek().getPositionMatrix();
            TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
            float f1 = -textRenderer.getWidth(text1) / 2.0F;
            textRenderer.draw(
                    text1, f1, (float)0, Colors.WHITE, false, matrix4f1, immediate, TextRenderer.TextLayerType.SEE_THROUGH, 0, LightmapTextureManager.applyEmission(0, 0));
            immediate.draw();
            matrices.pop();
            RenderUtilsV2.renderSolidBox(matrices,currentTask.lookAt.subtract(0.05,0.05,0.05),currentTask.lookAt.add(0.05,0.05,0.05), new Color(233,233,223,223));
            RenderUtilsV2.renderSolidBox(matrices,currentTask.lookAt.subtract(0.05,0.05,0.05),currentTask.lookAt.add(0.05,0.05,0.05), new Color(233,233,223,223));


            for (GatheringTask task: taskList){
                ResourceScanner.WynnResource res=task.getResource();
                Text text=Text.of(task.getResource().subtype+"  "+task.getRemainingCooldownSecondsString());
                Vec3d vec3d=task.getResource().getLocation().toCenterPos();
                matrices.push();
                matrices.translate(-camera.getPos().getX(),-camera.getPos().getY(),-camera.getPos().getZ());
                matrices.translate(vec3d.x, vec3d.y + 0.5, vec3d.z);
                matrices.multiply(MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation());
                matrices.scale(0.05F, -0.05F, 0.05F);
                Matrix4f matrix4f = matrices.peek().getPositionMatrix();
                float f = -textRenderer.getWidth(text) / 2.0F;
                textRenderer.draw(
                        text, f, (float)0, Colors.WHITE, false, matrix4f, immediate, TextRenderer.TextLayerType.SEE_THROUGH, 0, LightmapTextureManager.applyEmission(0, 0));
                immediate.draw();
                matrices.pop();
            }
            RenderSystem.enableDepthTest();
            RenderUtilsV2.renderLine(matrices,currentTask.lookAt,DebugData.bestTaskPos.toCenterPos().add(0,MinecraftClient.getInstance().player.getEyeHeight(EntityPose.STANDING)-0.5,0), new Color(233,233,223,223),1f);
            RenderUtilsV2.renderSolidBox(matrices,this.drop_spot.toCenterPos().subtract(0.5,0.5,0.5),this.drop_spot.toCenterPos().add(0.5,-0.45,0.5), new Color(255, 187, 85,223));

            RenderUtilsV2.renderSolidBox(matrices,DebugData.bestTaskPos.toCenterPos().subtract(0.5,0.5,0.5),DebugData.bestTaskPos.toCenterPos().add(0.5,-0.45,0.5), new Color(233,233,223,223));

        }

        private final List<BlockPos> badPositions=new ArrayList<>();

        private void processTravelToTask(GatheringTask task){
            if(task==null)return;
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return;
            boolean flag=false;
            // 优化：优先检查距离。如果已经在范围内，直接开始采集，无需关心是否正在寻路。
            if(currentTask.lookAt.subtract(MinecraftClient.getInstance().getCameraEntity().getEyePos()).length()<4.0){
                this.status=Status.GATHERING;
                processGatheringTask(task);
                flag=true;
                if(currentTask.gathering){
                    if (BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().isPathing()) {
                        BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().cancelEverything();
                    }
                    return;
                }
            }

            boolean isTraveling=BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().isPathing();
            // configBaritone(); // Moved to start(), no need to call every tick
            if(!isTraveling){
                BlockPos blockPos=DebugData.bestTaskPos=TaskSelector.findBestLocationOnTask(task,3.5,badPositions);
                if(blockPos!=null){
                    if(!flag){
                        badTickCount=0;

                    }
                    Goal goal=new GoalBlock(blockPos.getX(),blockPos.getY(),blockPos.getZ());
                    BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(goal);
                }else {
                    // 找不到路径时的临时处理：增加一点 badTick 或者暂时跳过
                    badTickCount++;
                    if(badTickCount > 20) {
                        // 尝试重置 baritone 或其他恢复逻辑
                        BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().cancelEverything();
                        badTickCount = 0;
                    }
                }
            }else {
                this.status=Status.MOVING;
            }

        }
        int badTickCount=0;
        private void processGatheringTask(GatheringTask task){
            if (task == null) return;
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return;

            // 1. Check if we should stop gathering (cooldown active or gathering completed)
            // But wait, 'gathering' flag depends on receiving XP messages usually.


            // 2. Aiming Logic
            // If already gathering and high progress, pre-aim at next task (Optimization)
            if(task.isGathering() && task.gatheringProgress > 0.8f){
                BlockPos blockPos = player.getBlockPos();
                GatheringTask predictTask = TaskManager.selectors.get(TaskManager.currentSelector).selectNextTask(blockPos.getX(), blockPos.getY(), blockPos.getZ(), this.taskList, task);
                if(predictTask != null){
                    // Smooth look at next task
                    Vec3d target = predictTask.getResource().lookAt;
                    ClientRotation.getInstance().clientLook(RotationUtils.toRotation(target.subtract(player.getEyePos())), 100, () -> {});
                }
            } else {
                // Look at current task
                ClientRotation.getInstance().clientLook(RotationUtils.toRotation(task.getLookAt().subtract(player.getEyePos())), 90, () -> {});
            }

            // 3. Increment bad tick if not gathering yet
            if(!task.isGathering()) {
                badTickCount++;
            } else {
                badTickCount = 0; // Reset if we are gathering
            }

            // 4. Clicking Logic
            // If we are gathering, we might want to continue clicking to finish, or stop if it's auto-gathered?
            // Usually we need to hold click.
            if (task.clickType == 1) { // Right Click
                PlayerController.getInstance().keepRightClicking(5);
                PlayerController.getInstance().keepLeftClicking(-1);
            } else { // Left Click
                PlayerController.getInstance().keepLeftClicking(5);
                PlayerController.getInstance().keepRightClicking(-1);
            }
            if(currentTask.gathering){
                PlayerController.getInstance().keepLeftClicking(-1);
                PlayerController.getInstance().keepRightClicking(-1);
            }
            if(task.isOnCooldown()){
                PlayerController.getInstance().keepLeftClicking(-1);
                PlayerController.getInstance().keepRightClicking(-1);
                badTickCount=0;
                return;
            }
            // 5. Bad Positioning Handling
            // If we tried for too long (e.g. 2-3 seconds) and didn't start gathering (no xp message), mark position bad
            if(badTickCount >= 17 && !currentTask.isGathering()){
                player.sendMessage(Text.of("§cTimeout gathering at position. Mark bad: " + task.generateId()), false);
                if (DebugData.bestTaskPos != null) {
                    this.badPositions.add(DebugData.bestTaskPos);
                }
                badTickCount=0;
                // Stop clicking
                PlayerController.getInstance().keepLeftClicking(-1);
                PlayerController.getInstance().keepRightClicking(-1);
                // Repositioning will happen in processTravelToTask on next ticks since we aren't gathering
                this.status = Status.IDLE; // Reset status to trigger pathfinding again if needed
                currentTask = null; // Force re-selection or re-pathing
            }
        }
        private Entity nearestMob;
        private void processDanger() {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return;
            danger.setLowHealth(player.getHealth() < player.getMaxHealth() * 0.47);
            danger.setBeAttacked(player.hurtTime > 0);

            boolean mobNearby = false;
            if (player.clientWorld != null) {
                for (net.minecraft.entity.Entity e : player.clientWorld.getEntities()) {
                    if (e instanceof DisplayEntity.TextDisplayEntity &&e.distanceTo(player)<14&& !(e == player)) {
//                        System.out.println(((DisplayEntity.TextDisplayEntity) e).getText().getString());

                        if(((DisplayEntity.TextDisplayEntity) e).getText().getString().contains(new String(new byte[]{-13,-112,-128,-126}))&&player.canSee(e)){
                            mobNearby = true;
                            nearestMob=e;
                            lastMobSeenTime = System.currentTimeMillis();

                            break;
                        }
                        nearestMob=null;
                    }
                }
            }

            danger.setHasMobNearby(mobNearby || (System.currentTimeMillis() - lastMobSeenTime < 5000));
        }

        private void updateBestTool() {
            if (currentTask == null) return;
            if(status== Status.PAUSED)return;
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player == null) return;

            String type = currentTask.getResource().getType();
            if (type == null) return;

            String keyword = "";
            switch (type.toLowerCase()) {
                case "farming" -> keyword = "scythe";
                case "mining" -> keyword = "pickaxe";
                case "woodcutting" -> keyword = "axe";
                case "fishing" -> keyword = "rod";
            }

            if (keyword.isEmpty()) return;

            int bestSlot = -1;
            // Iterate hotbar (0-8)
            for (int i = 0; i < 9; i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (stack.isEmpty()) continue;
                String name = stack.getName().getString().toLowerCase();
                if (name.contains(keyword)) {
                    bestSlot = i;
                    this.tool_durability_left = stack.getMaxDamage() - stack.getDamage();
                    this.bestToolIndex = i;
                    // 输出 lore
                    String c=stack.getComponents().get(DataComponentTypes.LORE).lines().getLast().getString();
                    if(c.startsWith("§3Gathering Tool")){
                        String d=c.substring(20,c.indexOf('/')).trim();
                        this.tool_durability_left=Integer.parseInt(d);
                    }

                    break;
                }
            }

            if (bestSlot != -1 && player.getInventory().selectedSlot != bestSlot) {
                player.getInventory().selectedSlot = bestSlot;
            }
        }

        public void configBaritone(){
            BaritoneAPI.getSettings().allowBreak.value=false;
            BaritoneAPI.getSettings().allowPlace.value=false;
            BaritoneAPI.getSettings().renderPath.value=false;
            BaritoneAPI.getSettings().renderGoal.value=false;

        }















    }














}

