package com.saae.gui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import com.saae.tile.TileMultiControllerSA;
import com.saae.util.LangSAAE;
import com.sc.block.BlockFactorySC;
import com.sc.init.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;
import org.lwjgl.opengl.GL11;

/** Factory group screen. Layout and mouse coordinates share one scaled drawing surface. */
public class GuiMultiControllerSA extends GuiContainer {
    private static final int W=640, H=350, WHITE=0xffe6f4f3, MUTED=0xff9ec7c3,
        GOLD=0xffffb348, GREEN=0xff88d692, RED=0xffe89e85, EDGE=0xff376663;
    private static final int ORDERS=100, PLANTS=101, BACK=102, RENAME=103, UNIT_MB=104, UNIT_BUCKETS=105;
    private static boolean chemBuckets = false; // default to mB to match the ME Fluid Terminal
    private final ContainerMultiControllerSA container;
    private final List<Hit> hits = new ArrayList<Hit>();
    private boolean plants;
    private GuiTextField editor;
    private String editingId="";
    private float scale, left, top;
    private Method smoothWidth, smoothDraw, smoothSupports;
    private Object smoothFont;

    public GuiMultiControllerSA(TileMultiControllerSA tile) {
        super(new ContainerMultiControllerSA(tile));
        container=(ContainerMultiControllerSA)inventorySlots;
        // The launcher pack supplies the same typeface used by its achievements screen.
        try {
            Class<?> type=Class.forName("com.silicongate.menu.SGFont");
            smoothFont=type.getMethod("get",float.class).invoke(null,10f);
            smoothWidth=type.getMethod("width",String.class);
            smoothSupports=type.getMethod("canDisplay",String.class);
            smoothDraw=type.getMethod("draw",String.class,float.class,float.class,int.class);
        } catch (ReflectiveOperationException absent) { smoothFont=null; }
    }

    private String tr(String key) { return LangSAAE.tr("saae.multi."+key); }
    @Override public void initGui() {
        xSize=width;
        ySize=height;
        super.initGui();
    }
    private void text(String s,int x,int y,int room,int color,float size,boolean centered) {
        if (s.isEmpty()) return;
        float width=fontRendererObj.getStringWidth(s);
        boolean smooth=false;
        if (smoothFont!=null) {
            try {
                smooth=(Boolean)smoothSupports.invoke(smoothFont,s);
                if(smooth) width=(Float)smoothWidth.invoke(smoothFont,s);
            } catch (ReflectiveOperationException ex) { smooth=false; smoothFont=null; }
        }
        float k=Math.min(size,room/Math.max(1f,width));
        GL11.glPushMatrix();
        GL11.glTranslatef(x+(centered?(room-width*k)/2:0),y,0);
        GL11.glScalef(k,k,1);
        if (smooth) {
            try { smoothDraw.invoke(smoothFont,s,0f,0f,color); }
            catch (ReflectiveOperationException ex) { smooth=false; smoothFont=null; }
        }
        if (!smooth) fontRendererObj.drawString(s,0,0,color);
        GL11.glPopMatrix();
    }
    private void label(String s,int x,int y,int room,int color) { text(s,x,y,room,color,1,false); }
    private void center(String s,int x,int y,int room,int color) { text(s,x,y,room,color,1,true); }

    private void box(int x,int y,int w,int h,boolean selected) {
        int edge=selected?GOLD:EDGE;
        drawRect(x+1,y+1,x+w-1,y+h-1,selected?0xd3264143:0xc6102629);
        drawRect(x+1,y,x+w-1,y+1,edge); drawRect(x+1,y+h-1,x+w-1,y+h,edge);
        drawRect(x,y+1,x+1,y+h-1,edge); drawRect(x+w-1,y+1,x+w,y+h-1,edge);
    }
    private static final class Hit {
        final int id,x,y,w,h;
        Hit(int id,int x,int y,int w,int h){this.id=id;this.x=x;this.y=y;this.w=w;this.h=h;}
        boolean contains(float a,float b){return a>=x && b>=y && a<x+w && b<y+h;}
    }
    private void button(int id,String name,int x,int y,int w,int h,boolean selected) {
        box(x,y,w,h,selected);
        center(name,x+2,y+(h-10)/2,w-4,selected?GOLD:WHITE);
        hits.add(new Hit(id,x,y,w,h));
    }
    private void icon(ItemStack s,int x,int y,int size,boolean offline) {
        if(s==null)return;
        GL11.glPushMatrix(); GL11.glTranslatef(x,y,0);
        GL11.glScalef(size/16f,size/16f,1);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj,mc.getTextureManager(),s,0,0);
        RenderHelper.disableStandardItemLighting(); GL11.glDisable(GL11.GL_DEPTH_TEST);
        if(offline) drawRect(0,0,16,16,0x92767d7d);
        GL11.glPopMatrix(); GL11.glColor4f(1,1,1,1);
    }
    private static ItemStack controller(int section,int lines) {
        Block block=section==0?ModBlocks.factoryAdv:section==1?ModBlocks.factoryChemAdv:
            lines==1?ModBlocks.factoryElec:ModBlocks.factoryElecAdv;
        return new ItemStack(block,1,BlockFactorySC.CONTROLLER);
    }
    private void productIcon(int line,int x,int y) {
        if(line>=TileMultiControllerSA.CHEMISTRY) {
            GuiStyleSA.fluid(mc,TileEntityFactoryChemAdvSC.fluid(line-TileMultiControllerSA.CHEMISTRY+1),x,y,16,16);
        } else icon(container.tile.product(line),x,y,16,false);
    }
    private int value(NBTTagCompound n,String key,int index) {
        int[] values=n.getIntArray(key);
        return index<values.length?values[index]:0;
    }

    @Override protected void drawGuiContainerBackgroundLayer(float f,int mx,int my) {
        NBTTagCompound n=container.data();
        hits.clear();
        scale=Math.min(width/(float)W,height/(float)H);
        left=(width-W*scale)/2; top=(height-H*scale)/2;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix(); GL11.glTranslatef(left,top,0); GL11.glScalef(scale,scale,1);
        GL11.glDisable(GL11.GL_LIGHTING); GL11.glDisable(GL11.GL_DEPTH_TEST);
        text(LangSAAE.tr("tile.siliconageae2.multiController.name").toUpperCase(java.util.Locale.ROOT),5,3,630,WHITE,1.55f,true);
        box(4,26,145,294,false); box(154,26,482,294,false);
        center(tr("sections"),8,33,137,WHITE);
        int section=n.getInteger("section"), y=52;
        for(int i=0;i<3;i++) {
            if(value(n,"families",i)==0)continue;
            boolean selected=i==section;
            box(9,y,135,34,selected);
            if(i==1) icon(new ItemStack(net.minecraft.init.Items.potionitem),15,y+9,16,false);
            else icon(container.tile.product(i==0?0:TileMultiControllerSA.ELECTRONICS+2),15,y+9,16,false);
            label(tr("family"+i),35,y+11,104,selected?GOLD:WHITE);
            hits.add(new Hit(50+i,9,y,135,34)); y+=39;
        }
        button(ORDERS,tr("orders"),158,29,79,22,!plants);
        button(PLANTS,tr("plants")+" ("+n.getInteger("count")+")",239,29,88,22,plants);
        if(n.hasKey("other")) merge(n);
        else if(n.getInteger("visible")==0) center(tr("empty"),160,151,470,MUTED);
        else if(plants) factories(n,section);
        else orders(n,section);
        button(BACK,tr("back"),253,325,134,21,false);
        GL11.glPopMatrix(); GL11.glPopAttrib();
    }
    private void pager(int page,int pages,int x,int y,int prev,int next) {
        if(pages<2)return;
        if(page>0)button(prev,"<",x,y,17,16,false);
        center((page+1)+"/"+pages,x+19,y+3,33,MUTED);
        if(page+1<pages)button(next,">",x+54,y,17,16,false);
    }
    private boolean thousandStep() {
        return isCtrlKeyDown() && isShiftKeyDown();
    }
    private static String formatInt(long v) {
        String s = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append(' ');
            sb.append(s.charAt(i));
        }
        return (v < 0 ? "-" : "") + sb.toString();
    }
    private static String formatChem(long mb, boolean buckets) {
        if (!buckets) return formatInt(mb);
        long whole = mb / 1000L;
        long rem = Math.abs(mb % 1000L);
        if (rem == 0) return formatInt(whole);
        long tenths = rem / 100L;
        return tenths == 0 ? formatInt(whole) : (formatInt(whole) + "." + tenths);
    }
    private void orders(NBTTagCompound n,int section) {
        boolean chem = section == 1;
        label(tr("products"+section),163,60,152,GOLD);
        if (chem) {
            button(UNIT_MB,tr("unit.mb"),320,56,44,18,!chemBuckets);
            button(UNIT_BUCKETS,tr("unit.buckets"),367,56,64,18,chemBuckets);
        }
        text(tr(!n.getBoolean("online")?"offline":n.getBoolean("leader")?"leader":"passive"),440,60,190,MUTED,1,true);
        String[] keys={"product","stock","keep","cpu","work","plants"};
        int[] col={160,309,369,466,511,576,631};
        box(159,79,473,181,false);
        for(int i=0;i<keys.length;i++){
            center(tr(keys[i]),col[i]+2,89,col[i+1]-col[i]-4,WHITE);
            if(i>0)drawRect(col[i],80,col[i]+1,259,EDGE);
        }
        int first=n.getInteger("first"),end=n.getInteger("start")+n.getInteger("length");
        boolean thousand = thousandStep();
        int buttonWidth = thousand ? (chem && !chemBuckets ? 24 : 30) : 15;
        String minusLbl = thousand ? (chem && !chemBuckets ? "-1M" : "-1 000") : "-";
        String plusLbl = thousand ? (chem && !chemBuckets ? "+1M" : "+1 000") : "+";
        for(int r=0;r<4 && first+r<end;r++){
            int l=first+r,y=107+38*r;
            drawRect(160,y,631,y+1,EDGE);
            productIcon(l,164,y+11);
            label(container.tile.productName(l),184,y+14,121,value(n,"available",l)>0?WHITE:MUTED);
            long st = value(n,"stock",l), kp = value(n,"keep",l), ord = value(n,"orders",l), asg = value(n,"assigned",l);
            center(chem ? formatChem(st, chemBuckets) : ""+st,311,y+14,56,WHITE);
            button(r,minusLbl,372,y+8,buttonWidth,20,false);
            center(chem ? formatChem(kp * 1000L, chemBuckets) : ""+kp,373+buttonWidth,y+14,89-2*buttonWidth,WHITE);
            button(4+r,plusLbl,463-buttonWidth,y+8,buttonWidth,20,false);
            center(chem ? formatChem(ord, chemBuckets) : ""+ord,468,y+14,41,WHITE);
            center(chem ? formatChem(asg, chemBuckets) : ""+asg,513,y+14,61,WHITE);
            center(""+value(n,"available",l),578,y+14,51,WHITE);
        }
        if(chem) {
            label(tr(chemBuckets ? "units.buckets" : "units.mb"),163,265,380,MUTED);
            label(tr(chemBuckets ? "step.buckets" : "step.mb"),163,296,380,MUTED);
        } else {
            label(tr("step"),163,296,350,MUTED);
        }
        pager(n.getInteger("productPage"),n.getInteger("pages"),554,292,35,36);
    }
    private void factories(NBTTagCompound n,int section) {
        box(158,55,167,260,false); box(329,55,303,260,false);
        center(tr("list"),160,63,163,WHITE);
        int page=n.getInteger("page");
        for(int i=0;i<4;i++){
            NBTTagCompound row=n.getCompoundTag("row"+i);
            if(!row.hasKey("id"))continue;
            int y=81+49*i;
            boolean chosen=row.getString("id").equals(n.getString("selected"));
            String title=row.getString("name");
            if(title.isEmpty())title=tr("factory")+" №"+(page*4+i+1);
            boolean online=row.getBoolean("online");
            ItemStack block=controller(section,row.getInteger("lines"));
            box(163,y,157,46,chosen);
            icon(block,168,y+10,25,!online);
            label(title,198,y+3,118,WHITE);
            label(tr(row.getBoolean("detach")?"draining":online?"online":"offline"),198,y+17,118,online?GREEN:RED);
            label(row.getString("pos"),198,y+31,118,MUTED);
            hits.add(new Hit(20+i,163,y,157,46));
            if(chosen) details(n,row,title,block);
        }
        pager(page,(n.getInteger("visible")+3)/4,204,290,16,17);
    }
    private void details(NBTTagCompound n,NBTTagCompound row,String title,ItemStack block) {
        boolean online=row.getBoolean("online");
        icon(block,337,64,28,!online);
        if(editor!=null && !editingId.equals(row.getString("id")))editor=null;
        if(editor==null) {
            text(title,371,61,249,WHITE,1.25f,false);
            hits.add(new Hit(RENAME,369,57,253,23));
        } else editor.drawTextBox();
        label(block.getDisplayName(),371,81,253,MUTED);
        if(online){
            box(334,104,292,140,false);
            label(tr("line"),341,110,125,WHITE); label(tr("status"),482,110,140,WHITE);
            int start=row.getInteger("offset"),length=row.getInteger("lines");
            int pg=Math.min(n.getInteger("productPage"),(length-1)/4);
            for(int r=0;r<4 && pg*4+r<length;r++) {
                int l=start+pg*4+r,y=125+r*29,missing=row.getInteger("missing"+l),state=row.getInteger("state"+l);
                drawRect(335,y,625,y+1,EDGE);
                productIcon(l,339,y+6); label(container.tile.productName(l),358,y+9,117,WHITE);
                String reason=missing>=0?LangSAAE.tr("sc.gui.factory.line.state.nomachine",
                    LangSAAE.tr(row.hasKey("machine"+l)?row.getString("machine"+l)+".name":"sc.gui.factory.line.kinds."+missing)):tr("state"+state);
                label(reason,481,y+9,140,missing>=0?MUTED:state==13?GREEN:state>=3&&state<=12?GOLD:MUTED);
            }
            pager(pg,(length+3)/4,548,249,35,36);
        } else {
            label(tr("unknown"),340,136,278,MUTED); label(row.getString("pos"),340,159,278,WHITE);
        }
        button(24,tr("detach"),506,286,118,21,false);
    }
    private void merge(NBTTagCompound n){
        label(tr("conflict"),164,64,455,GOLD);
        label(tr("against")+" "+n.getString("otherPos"),164,85,455,MUTED);
        for(int r=0;r<4;r++){
            int l=n.getInteger("first")+r,y=110+r*32;
            label(container.tile.productName(l),165,y+4,200,WHITE);
            boolean source=(n.getInteger("choices") & 1<<l)!=0;
            button(30+r,tr(source?"other":"here")+" "+value(n,source?"otherKeep":"keep",l),380,y,180,22,source);
        }
        button(34,tr("merge"),165,281,300,23,false);
        pager(n.getInteger("productPage"),8,551,283,35,36);
    }
    @Override protected void mouseClicked(int mx,int my,int b) {
        if(b!=0 || scale<=0)return;
        for(Hit hit:hits){
            if(!hit.contains((mx-left)/scale,(my-top)/scale))continue;
            int id=hit.id;
            editor=null;
            if(id==BACK)mc.thePlayer.closeScreen();
            else if(id==RENAME) {
                NBTTagCompound n=container.data();
                editingId=n.getString("selected");
                editor=new GuiTextField(fontRendererObj,370,60,243,17);
                editor.setMaxStringLength(RenameFactorySA.MAX_NAME);
                for(int i=0;i<4;i++){
                    NBTTagCompound row=n.getCompoundTag("row"+i);
                    if(editingId.equals(row.getString("id")))editor.setText(row.getString("name"));
                }
                editor.setFocused(true);
            }
            else if(id==ORDERS || id==PLANTS)plants=id==PLANTS;
            else if(id==UNIT_MB) chemBuckets=false;
            else if(id==UNIT_BUCKETS) chemBuckets=true;
            else {
                if(id<8)id+=thousandStep()?ContainerMultiControllerSA.THOUSAND_BASE:isCtrlKeyDown()?40:isShiftKeyDown()?8:0;
                mc.playerController.sendEnchantPacket(container.windowId,id);
            }
            return;
        }
        if(editor!=null)editor.mouseClicked((int)((mx-left)/scale),(int)((my-top)/scale),b);
    }
    @Override protected void keyTyped(char ch,int key) {
        if(editor==null){super.keyTyped(ch,key);return;}
        if(key==28 || key==156){
            RenameFactorySA.send(container.windowId,editingId,editor.getText());
            editor=null;
        } else if(key==1)editor=null;
        else editor.textboxKeyTyped(ch,key);
    }
}
