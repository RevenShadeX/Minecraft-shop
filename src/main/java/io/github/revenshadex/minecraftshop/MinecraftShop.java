package io.github.revenshadex.minecraftshop;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.*;
import java.lang.reflect.Method;
import java.sql.*;
import java.util.*;

public final class MinecraftShop extends JavaPlugin implements Listener {
    private static final String MAIN="§8Auction House";
    private static final String BROWSE="§8Browse Listings";
    private static final String DETAIL="§8Listing Details";
    private static final String CONFIRM="§8Confirm Purchase";
    private static final String SELL="§8Create Listing";
    private static final String MINE="§8My Listings";
    private static final String MAIL="§8Returned Items";
    private Connection db;
    private Object economy;
    private Class<?> economyClass;
    private final Map<UUID,Draft> drafts=new HashMap<>();
    private final Map<UUID,Integer> selected=new HashMap<>();
    private final Map<UUID,Scoreboard> previousBoards=new HashMap<>();
    private final Map<UUID,Scoreboard> statusBoards=new HashMap<>();
    private record Draft(ItemStack item,double price) {}
    private record Listing(int id,UUID seller,String sellerName,ItemStack item,double price,long expires) {}

    @Override public void onEnable() {
        saveDefaultConfig();
        try {
            Class.forName("org.sqlite.JDBC");
            db=DriverManager.getConnection("jdbc:sqlite:"+getDataFolder().toPath().resolve("auction.db"));
            try(Statement s=db.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS listings(id INTEGER PRIMARY KEY AUTOINCREMENT,seller TEXT NOT NULL,seller_name TEXT NOT NULL,item TEXT NOT NULL,price REAL NOT NULL,expires INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS mail(id INTEGER PRIMARY KEY AUTOINCREMENT,owner TEXT NOT NULL,item TEXT NOT NULL,reason TEXT NOT NULL)");
            }
        } catch(Exception e) { getLogger().severe("Could not open auction database: "+e.getMessage()); getServer().getPluginManager().disablePlugin(this); return; }
        setupEconomy();
        getServer().getPluginManager().registerEvents(this,this);
        Bukkit.getScheduler().runTaskTimer(this,this::expireListings,20L*60,20L*60);
        if(getConfig().getBoolean("status.enabled",true)) {
            for(Player player:Bukkit.getOnlinePlayers()) showStatus(player);
            Bukkit.getScheduler().runTaskTimer(this,()->{for(Player player:Bukkit.getOnlinePlayers()) updateStatus(player);},20L,20L);
        }
        getLogger().info("MinecraftShop enabled.");
    }
    @Override public void onDisable(){
        for(Player player:Bukkit.getOnlinePlayers()) restoreStatus(player);
        try{if(db!=null)db.close();}catch(SQLException ignored){}
    }

    private void setupEconomy() {
        try {
            economyClass=Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> reg=Bukkit.getServicesManager().getRegistration((Class)economyClass);
            if(reg!=null) economy=reg.getProvider();
        } catch(Exception ignored) { economy=null; }
        if(economy==null) getLogger().warning("Vault economy not found. Install Vault and an economy provider (EssentialsX Economy).");
    }
    private boolean economyReady(){ if(economy==null)setupEconomy(); return economy!=null; }
    private boolean money(Player p,double amount,boolean withdraw) {
        try {
            Method m=economyClass.getMethod(withdraw?"withdrawPlayer":"depositPlayer",OfflinePlayer.class,double.class);
            Object response=m.invoke(economy,p,amount);
            return (boolean)response.getClass().getMethod("transactionSuccess").invoke(response);
        } catch(Exception e){getLogger().warning("Economy transaction failed: "+e.getMessage());return false;}
    }
    private boolean paySeller(UUID uuid,double amount) {
        try {
            OfflinePlayer p=Bukkit.getOfflinePlayer(uuid);
            Object response=economyClass.getMethod("depositPlayer",OfflinePlayer.class,double.class).invoke(economy,p,amount);
            return (boolean)response.getClass().getMethod("transactionSuccess").invoke(response);
        }catch(Exception e){getLogger().warning("Seller payment failed: "+e.getMessage());return false;}
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Players only.");return true;}
        openMain(p);return true;
    }
    private ItemStack button(Material type,String name,String... lore){
        ItemStack it=new ItemStack(type);ItemMeta m=it.getItemMeta();
        m.setDisplayName(name);m.setLore(Arrays.asList(lore));it.setItemMeta(m);return it;
    }
    private void fill(Inventory inv){ItemStack pane=button(Material.BLACK_STAINED_GLASS_PANE," ");for(int i=0;i<inv.getSize();i++)inv.setItem(i,pane);}
    private void openMain(Player p){
        Inventory inv=Bukkit.createInventory(null,54,MAIN);fill(inv);
        inv.setItem(20,button(Material.BARREL,"§a§lBrowse Listings","§7View items listed by players."));
        inv.setItem(22,button(Material.GOLD_INGOT,"§6§lSell an Item","§7Hold the item you want to list."));
        inv.setItem(24,button(Material.CHEST,"§b§lMy Listings","§7Manage and cancel your listings."));
        inv.setItem(31,button(Material.HOPPER,"§e§lReturned Items","§7Claim items returned to you."));
        inv.setItem(49,button(Material.BARRIER,"§cClose"));p.openInventory(inv);
    }
    private void openBrowse(Player p,int page){
        List<Listing> all=listings();int pages=Math.max(1,(all.size()+44)/45);page=Math.max(0,Math.min(page,pages-1));selected.put(p.getUniqueId(),page);
        Inventory inv=Bukkit.createInventory(null,54,BROWSE);fill(inv);
        int from=page*45;
        for(int i=0;i<45&&from+i<all.size();i++){
            Listing l=all.get(from+i);ItemStack icon=l.item().clone();ItemMeta m=icon.getItemMeta();
            List<String> lore=m.hasLore()?new ArrayList<>(m.getLore()):new ArrayList<>();
            lore.add("§7Seller: §f"+l.sellerName());lore.add("§7Price: §6"+format(l.price()));lore.add("§eClick to view");
            m.setLore(lore);icon.setItemMeta(m);inv.setItem(i,icon);
        }
        inv.setItem(45,button(Material.ARROW,"§ePrevious Page"));inv.setItem(49,button(Material.BARRIER,"§cBack"));
        inv.setItem(53,button(Material.ARROW,"§eNext Page","§7Page "+(page+1)+" / "+pages));p.openInventory(inv);
    }
    private void openDetail(Player p,int id){
        Listing l=getListing(id);if(l==null){p.sendMessage("§cThat listing is no longer available.");openBrowse(p,0);return;}
        Inventory inv=Bukkit.createInventory(null,27,DETAIL);fill(inv);
        ItemStack display=l.item().clone();ItemMeta meta=display.getItemMeta();meta.setLore(List.of("§7Seller: §f"+l.sellerName(),"§7Price: §6"+format(l.price()),"§7Listing #"+l.id()));display.setItemMeta(meta);
        inv.setItem(13,display);inv.setItem(11,button(Material.GOLD_INGOT,"§a§lBuy","§7Purchase for §6"+format(l.price())));
        inv.setItem(15,button(Material.ARROW,"§eBack to Listings"));inv.setItem(22,button(Material.BARRIER,"§cClose"));selected.put(p.getUniqueId(),id);p.openInventory(inv);
    }
    private void openBuyConfirm(Player p,int id){
        Listing l=getListing(id);if(l==null){p.sendMessage("§cThis listing is no longer available.");openBrowse(p,0);return;}
        Inventory inv=Bukkit.createInventory(null,27,CONFIRM);fill(inv);inv.setItem(13,l.item().clone());
        inv.setItem(11,button(Material.LIME_CONCRETE,"§a§lConfirm Purchase","§7Total: §6"+format(l.price())));
        inv.setItem(15,button(Material.RED_CONCRETE,"§cCancel"));selected.put(p.getUniqueId(),id);p.openInventory(inv);
    }
    private void openSell(Player p){
        ItemStack hand=p.getInventory().getItemInMainHand();
        if(hand.getType().isAir()){p.sendMessage("§cHold the item you want to sell in your main hand.");return;}
        double min=getConfig().getDouble("auction.minimum-price",1);
        drafts.put(p.getUniqueId(),new Draft(hand.clone(),min));
        renderSell(p);
    }
    private void renderSell(Player p){
        Draft d=drafts.get(p.getUniqueId());if(d==null)return;
        Inventory inv=Bukkit.createInventory(null,45,SELL);fill(inv);inv.setItem(13,d.item().clone());
        inv.setItem(10,button(Material.RED_STAINED_GLASS_PANE,"§c-1000"));inv.setItem(11,button(Material.RED_STAINED_GLASS_PANE,"§c-100"));
        inv.setItem(12,button(Material.RED_STAINED_GLASS_PANE,"§c-10"));inv.setItem(14,button(Material.LIME_STAINED_GLASS_PANE,"§a+10"));
        inv.setItem(15,button(Material.LIME_STAINED_GLASS_PANE,"§a+100"));inv.setItem(16,button(Material.LIME_STAINED_GLASS_PANE,"§a+1000"));
        inv.setItem(22,button(Material.GOLD_INGOT,"§6§lPrice: "+format(d.price()),"§7Use the buttons to change the price."));
        inv.setItem(30,button(Material.LIME_CONCRETE,"§a§lCreate Listing","§7List the entire held stack."));
        inv.setItem(32,button(Material.BARRIER,"§cCancel"));p.openInventory(inv);
    }
    private void openMine(Player p){
        List<Listing> mine=listings().stream().filter(l->l.seller().equals(p.getUniqueId())).toList();
        Inventory inv=Bukkit.createInventory(null,54,MINE);fill(inv);
        for(int i=0;i<Math.min(45,mine.size());i++){
            Listing l=mine.get(i);ItemStack icon=l.item().clone();ItemMeta m=icon.getItemMeta();m.setLore(List.of("§7Price: §6"+format(l.price()),"§7Listing #"+l.id(),"§cClick to cancel and return item"));icon.setItemMeta(m);inv.setItem(i,icon);
        }
        inv.setItem(49,button(Material.BARRIER,"§cBack"));p.openInventory(inv);
    }
    private void openMail(Player p){
        List<Mail> mail=mail(p.getUniqueId());Inventory inv=Bukkit.createInventory(null,54,MAIL);fill(inv);
        for(int i=0;i<Math.min(45,mail.size());i++){Mail m=mail.get(i);ItemStack it=m.item().clone();ItemMeta meta=it.getItemMeta();meta.setLore(List.of("§7"+m.reason(),"§eClick to claim"));it.setItemMeta(meta);inv.setItem(i,it);}
        inv.setItem(49,button(Material.HOPPER,"§eClaim All","§7Collect all returned items."));inv.setItem(53,button(Material.BARRIER,"§cBack"));p.openInventory(inv);
    }
    private record Mail(int id,ItemStack item,String reason){}
    private void handleBuy(Player p,int id){
        Listing l=getListing(id);if(l==null){p.sendMessage("§cListing unavailable.");openBrowse(p,0);return;}
        if(l.seller().equals(p.getUniqueId())){p.sendMessage("§cYou cannot buy your own listing.");return;}
        if(!economyReady()){p.sendMessage("§cThe server economy is unavailable. Contact an administrator.");return;}
        try(PreparedStatement ps=db.prepareStatement("DELETE FROM listings WHERE id=?")) {
            ps.setInt(1,id);
            if(ps.executeUpdate()!=1){p.sendMessage("§cListing changed. Refresh the auction house.");openBrowse(p,0);return;}
        } catch(SQLException e){p.sendMessage("§cPurchase could not be completed.");getLogger().severe(e.getMessage());return;}
        if(!money(p,l.price(),true)){restoreListing(l);p.sendMessage("§cYou do not have enough money.");return;}
        if(!paySeller(l.seller(),l.price())){
            boolean refunded=money(p,l.price(),false);restoreListing(l);
            p.sendMessage(refunded?"§cPayment failed. Your money was refunded.":"§cPayment failed. Contact an administrator immediately.");
            return;
        }
        giveOrMail(p,l.item(),"Purchased item");p.sendMessage("§aPurchase complete for §6"+format(l.price())+"§a.");openBrowse(p,0);
    }
    private void restoreListing(Listing l){
        try(PreparedStatement ps=db.prepareStatement("INSERT OR REPLACE INTO listings(id,seller,seller_name,item,price,expires) VALUES(?,?,?,?,?,?)")){
            ps.setInt(1,l.id());ps.setString(2,l.seller().toString());ps.setString(3,l.sellerName());ps.setString(4,encode(l.item()));ps.setDouble(5,l.price());ps.setLong(6,l.expires());ps.executeUpdate();
        }catch(Exception e){getLogger().severe("CRITICAL: could not restore listing #"+l.id()+": "+e.getMessage());}
    }
    private void createListing(Player p){
        Draft d=drafts.get(p.getUniqueId());if(d==null)return;
        ItemStack hand=p.getInventory().getItemInMainHand();
        if(hand.getType()!=d.item().getType()||hand.getAmount()!=d.item().getAmount()){p.sendMessage("§cYour held item changed. Start again.");drafts.remove(p.getUniqueId());openMain(p);return;}
        int max=getConfig().getInt("auction.max-active-listings-per-player",10);
        if(listings().stream().filter(l->l.seller().equals(p.getUniqueId())).count()>=max){p.sendMessage("§cYou have reached your active listing limit.");return;}
        try(PreparedStatement ps=db.prepareStatement("INSERT INTO listings(seller,seller_name,item,price,expires) VALUES(?,?,?,?,?)")){
            ps.setString(1,p.getUniqueId().toString());ps.setString(2,p.getName());ps.setString(3,encode(d.item()));ps.setDouble(4,d.price());
            ps.setLong(5,System.currentTimeMillis()+getConfig().getLong("auction.default-expiry-hours",72)*3600000L);ps.executeUpdate();
            int left=hand.getAmount()-d.item().getAmount();if(left<=0)p.getInventory().setItemInMainHand(null);else hand.setAmount(left);
            drafts.remove(p.getUniqueId());p.sendMessage("§aYour item is now listed for §6"+format(d.price())+"§a.");openMain(p);
        }catch(Exception e){getLogger().severe("Listing creation failed: "+e.getMessage());p.sendMessage("§cCould not create listing. Your item was not removed.");}
    }
    private void cancelListing(Player p,int id){
        Listing l=getListing(id);if(l==null||!l.seller().equals(p.getUniqueId())){p.sendMessage("§cListing not found.");openMine(p);return;}
        try(PreparedStatement ps=db.prepareStatement("DELETE FROM listings WHERE id=? AND seller=?")){
            ps.setInt(1,id);ps.setString(2,p.getUniqueId().toString());if(ps.executeUpdate()==1){giveOrMail(p,l.item(),"Cancelled listing");p.sendMessage("§aListing cancelled and item returned.");}
        }catch(SQLException e){p.sendMessage("§cCould not cancel listing.");}
        openMine(p);
    }
    private void giveOrMail(Player p,ItemStack item,String reason){Map<Integer,ItemStack> left=p.getInventory().addItem(item);for(ItemStack it:left.values())saveMail(p.getUniqueId(),it,reason);}
    private void saveMail(UUID owner,ItemStack item,String reason){try(PreparedStatement ps=db.prepareStatement("INSERT INTO mail(owner,item,reason) VALUES(?,?,?)")){ps.setString(1,owner.toString());ps.setString(2,encode(item));ps.setString(3,reason);ps.executeUpdate();}catch(Exception e){getLogger().severe("Could not save returned item: "+e.getMessage());}}
    private List<Mail> mail(UUID owner){List<Mail> out=new ArrayList<>();try(PreparedStatement ps=db.prepareStatement("SELECT id,item,reason FROM mail WHERE owner=? ORDER BY id")){ps.setString(1,owner.toString());try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Mail(rs.getInt(1),decode(rs.getString(2)),rs.getString(3)));}}catch(Exception e){getLogger().warning(e.getMessage());}return out;}
    private void claimAll(Player p){for(Mail m:mail(p.getUniqueId())){Map<Integer,ItemStack> left=p.getInventory().addItem(m.item());if(left.isEmpty())deleteMail(m.id());else{saveMail(p.getUniqueId(),left.values().iterator().next(),m.reason());deleteMail(m.id());}}p.sendMessage("§aReturned items collected where inventory space was available.");openMail(p);}
    private void deleteMail(int id){try(PreparedStatement ps=db.prepareStatement("DELETE FROM mail WHERE id=?")){ps.setInt(1,id);ps.executeUpdate();}catch(SQLException ignored){}}
    private void expireListings(){for(Listing l:listings())if(l.expires()<=System.currentTimeMillis()){try(PreparedStatement ps=db.prepareStatement("DELETE FROM listings WHERE id=? AND expires<=?")){ps.setInt(1,l.id());ps.setLong(2,System.currentTimeMillis());if(ps.executeUpdate()==1){saveMail(l.seller(),l.item(),"Expired listing");Player p=Bukkit.getPlayer(l.seller());if(p!=null)p.sendMessage("§eYour auction listing expired. Claim the returned item in /ah.");}}catch(SQLException e){getLogger().warning(e.getMessage());}}}
    private List<Listing> listings(){List<Listing> out=new ArrayList<>();try(Statement s=db.createStatement();ResultSet rs=s.executeQuery("SELECT id,seller,seller_name,item,price,expires FROM listings ORDER BY id DESC")){while(rs.next())out.add(new Listing(rs.getInt(1),UUID.fromString(rs.getString(2)),rs.getString(3),decode(rs.getString(4)),rs.getDouble(5),rs.getLong(6)));}catch(Exception e){getLogger().warning("Could not read listings: "+e.getMessage());}return out;}
    private Listing getListing(int id){return listings().stream().filter(l->l.id()==id).findFirst().orElse(null);}
    private String encode(ItemStack item)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(BukkitObjectOutputStream o=new BukkitObjectOutputStream(b)){o.writeObject(item);}return Base64.getEncoder().encodeToString(b.toByteArray());}
    private ItemStack decode(String data){try(BukkitObjectInputStream in=new BukkitObjectInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(data)))){return (ItemStack)in.readObject();}catch(Exception e){throw new IllegalStateException("Stored item could not be decoded",e);}}
    private String format(double v){return String.format(Locale.US,"%,.2f",v).replaceAll("\\.00$","");}

    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;String title=e.getView().getTitle();
        if(!Set.of(MAIN,BROWSE,DETAIL,CONFIRM,SELL,MINE,MAIL).contains(title))return;
        e.setCancelled(true);if(e.getClickedInventory()!=e.getView().getTopInventory())return;int slot=e.getRawSlot();
        switch(title){
            case MAIN -> {if(slot==20)openBrowse(p,0);else if(slot==22)openSell(p);else if(slot==24)openMine(p);else if(slot==31)openMail(p);else if(slot==49)p.closeInventory();}
            case BROWSE -> {if(slot<45){ItemStack it=e.getCurrentItem();if(it!=null&&!it.getType().isAir()){List<Listing> all=listings();int page=selected.getOrDefault(p.getUniqueId(),0);int idx=page*45+slot;if(idx<all.size())openDetail(p,all.get(idx).id());}}else if(slot==45)openBrowse(p,selected.getOrDefault(p.getUniqueId(),0)-1);else if(slot==53)openBrowse(p,selected.getOrDefault(p.getUniqueId(),0)+1);else if(slot==49)openMain(p);}
            case DETAIL -> {if(slot==11)openBuyConfirm(p,selected.getOrDefault(p.getUniqueId(),-1));else if(slot==15)openBrowse(p,0);else if(slot==22)p.closeInventory();}
            case CONFIRM -> {int id=selected.getOrDefault(p.getUniqueId(),-1);if(slot==11)handleBuy(p,id);else if(slot==15)openDetail(p,id);}
            case SELL -> {Draft d=drafts.get(p.getUniqueId());if(d==null)return;double delta=switch(slot){case 10->-1000;case 11->-100;case 12->-10;case 14->10;case 15->100;case 16->1000;default->0;};
                if(slot==30)createListing(p);else if(slot==32){drafts.remove(p.getUniqueId());openMain(p);}else if(delta!=0){double min=getConfig().getDouble("auction.minimum-price",1),max=getConfig().getDouble("auction.maximum-price",1_000_000_000);drafts.put(p.getUniqueId(),new Draft(d.item(),Math.max(min,Math.min(max,d.price()+delta))));renderSell(p);}}
            case MINE -> {if(slot<45){List<Listing> mine=listings().stream().filter(l->l.seller().equals(p.getUniqueId())).toList();if(slot<mine.size())cancelListing(p,mine.get(slot).id());}else if(slot==49)openMain(p);}
            case MAIL -> {if(slot==49)claimAll(p);else if(slot==53)openMain(p);}
        }
    }
    private void showStatus(Player p) {
        if(!getConfig().getBoolean("status.enabled",true))return;
        Scoreboard board=Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective=board.registerNewObjective("zenithstatus","dummy","§c§l"+getConfig().getString("status.server-name","BloodLust SPM"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        previousBoards.put(p.getUniqueId(),p.getScoreboard());
        statusBoards.put(p.getUniqueId(),board);
        p.setScoreboard(board);
        updateStatus(p);
    }
    private void updateStatus(Player p) {
        Scoreboard board=statusBoards.get(p.getUniqueId());
        if(board==null)return;
        Objective objective=board.getObjective("zenithstatus");
        if(objective==null)return;
        String[] lines={
            "§7Server: §f"+getConfig().getString("status.server-name","BloodLust SPM"),
            "§7IP: §f"+getConfig().getString("status.server-ip","Set in config"),
            "§7Online: §a"+Bukkit.getOnlinePlayers().size()+"§7/§f"+Bukkit.getMaxPlayers(),
            "§7Ping: §f"+p.getPing()+" ms",
            "§7Playtime: §f"+playtime(p),
            "§8 ",
            "§c§lBLOODLUST SPM"
        };
        for(String old:new HashSet<>(board.getEntries()))board.resetScores(old);
        int score=lines.length;
        for(int i=0;i<lines.length;i++) {
            String entry="§"+Integer.toHexString(i);
            Team team=board.getTeam("zs"+i);
            if(team==null)team=board.registerNewTeam("zs"+i);
            if(!team.hasEntry(entry))team.addEntry(entry);
            team.setPrefix(lines[i].length()>64?lines[i].substring(0,64):lines[i]);
            objective.getScore(entry).setScore(score--);
        }
    }
    private String playtime(Player p) {
        long seconds=p.getStatistic(org.bukkit.Statistic.PLAY_ONE_MINUTE)/20L;
        long hours=seconds/3600,minutes=(seconds%3600)/60;
        return hours+"h "+minutes+"m";
    }
    private void restoreStatus(Player p) {
        UUID id=p.getUniqueId();
        Scoreboard old=previousBoards.remove(id);
        statusBoards.remove(id);
        if(old!=null)p.setScoreboard(old);
    }
    @EventHandler public void join(org.bukkit.event.player.PlayerJoinEvent e){if(getConfig().getBoolean("status.enabled",true))showStatus(e.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent e){drafts.remove(e.getPlayer().getUniqueId());selected.remove(e.getPlayer().getUniqueId());previousBoards.remove(e.getPlayer().getUniqueId());statusBoards.remove(e.getPlayer().getUniqueId());}
}
