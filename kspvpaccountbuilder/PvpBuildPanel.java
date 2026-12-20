package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Skill;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.LinkBrowser;

final class PvpBuildPanel extends PluginPanel
{
    private final PvpBuildConfig config;
    private final KspPvpAccountBuilderPlugin plugin;
    private final JLabel mode=new JLabel();
    private final JComboBox<PvpBuildConfig.Membership> modeSelect=new JComboBox<>(PvpBuildConfig.Membership.values());
    private boolean updatingMode;
    private final JCheckBox sprint=new JCheckBox("Membership sprint");
    private final JCheckBox autoAdvance=new JCheckBox("Auto advance tasks");
    private final JLabel autoStatus=new JLabel();
    private final JButton selectNext=new JButton("Select recommended task");
    private PvpTask lastAutoTask;
    private PvpTask.Waypoint lastAutoWaypoint;
    private final JLabel supplyAdvice=new JLabel();
    private final JButton startTrainer=new JButton("Start selected crab training");
    private final JButton stopTrainer=new JButton("Stop trainer");
    private final JLabel trainerStatus=new JLabel();
    private boolean training,lastSprint;
    private final JLabel stats=new JLabel();
    private final JLabel lock=new JLabel();
    private final JButton acceptPrayer=new JButton("Accept current Prayer XP");
    private final JLabel prayerStatus=new JLabel();
    private final JLabel lampStatus=new JLabel();
    private PvpProgress.PrayerAcknowledgement pendingPrayer;
    private final JLabel funding=new JLabel();
    private final JLabel suggestion=new JLabel();
    private final DefaultListModel<PvpTask> model=new DefaultListModel<>();
    private final JList<PvpTask> list=new JList<>(model);
    private final JComboBox<String> filter=new JComboBox<>(new String[]{"All tasks","Quests","Combat training","Quest skills","Money makers"});
    private final JComboBox<PvpTask.Waypoint> locations=new JComboBox<>();
    private final JTextArea details=new JTextArea(14,18);
    private final JButton travelButton=new JButton("Travel to location");
    private final JButton stopButton=new JButton("Stop travel");
    private final JButton wikiButton=new JButton("Open Wiki guide");
    private final JLabel route=new JLabel();
    private PvpProgress.Snapshot snapshot;
    private String safety="Waiting for login";
    private boolean busy;
    private PvpBuildConfig.Membership lastMode;
    private String lastDetails="";

    PvpBuildPanel(KspPvpAccountBuilderPlugin plugin,PvpBuildConfig config)
    {
        super();
        this.plugin=plugin;this.config=config;
        setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));
        setBorder(new EmptyBorder(10,8,10,8));
        JLabel title=new JLabel("PvP Account Builder");
        title.setFont(title.getFont().deriveFont(Font.BOLD,15f));
        add(title);add(mode);add(modeSelect);add(sprint);add(autoAdvance);add(autoStatus);add(Box.createVerticalStrut(8));
        autoAdvance.setSelected(config.autoAdvance());
        autoAdvance.addActionListener(e -> {if(!updatingMode)plugin.setAutoAdvance(autoAdvance.isSelected());});
        sprint.setSelected(PvpSprintPolicy.active(config));
        sprint.addActionListener(e -> {if(!updatingMode)plugin.setSprint(sprint.isSelected());});
        modeSelect.setSelectedItem(config.membership());
        modeSelect.addActionListener(e -> {if(!updatingMode)plugin.setMembership((PvpBuildConfig.Membership)modeSelect.getSelectedItem());});
        add(stats);add(lock);add(acceptPrayer);add(prayerStatus);add(lampStatus);add(funding);
        acceptPrayer.setVisible(false);prayerStatus.setVisible(false);
        acceptPrayer.addActionListener(e -> confirmPrayer());add(supplyAdvice);add(Box.createVerticalStrut(8));
        add(suggestion);
        selectNext.addActionListener(e -> selectRecommended());
        add(selectNext);add(Box.createVerticalStrut(6));
        add(filter);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(7);
        list.setCellRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> l,Object value,int index,boolean selected,boolean focus){
                JLabel label=(JLabel)super.getListCellRendererComponent(l,value,index,selected,focus);
                PvpTask t=(PvpTask)value;
                PvpProgress.Status status=PvpProgress.evaluate(t,snapshot,config).status;
                label.setText((status==PvpProgress.Status.COMPLETE?"✓ ":status==PvpProgress.Status.LOCKED?"– ":"• ")+t.name);
                if(!selected)label.setForeground(status==PvpProgress.Status.COMPLETE?new Color(120,196,129):status==PvpProgress.Status.LOCKED?Color.GRAY:new Color(232,215,179));
                label.setToolTipText(t.name);
                return label;
            }
        });
        JScrollPane listScroll=new JScrollPane(list);
        listScroll.setPreferredSize(new Dimension(205,145));
        add(listScroll);add(Box.createVerticalStrut(5));
        details.setEditable(false);details.setLineWrap(true);details.setWrapStyleWord(true);
        details.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
        details.setBackground(getBackground());
        JScrollPane detailScroll=new JScrollPane(details);
        detailScroll.setPreferredSize(new Dimension(205,260));
        add(detailScroll);
        add(new JLabel("Destination"));
        add(locations);
        add(travelButton);add(stopButton);add(route);add(startTrainer);add(stopTrainer);add(trainerStatus);add(wikiButton);
        startTrainer.addActionListener(e -> plugin.startTrainer(list.getSelectedValue()));
        stopTrainer.addActionListener(e -> plugin.stopTrainer());
        JButton excluded=new JButton("Protected XP / exclusions");
        excluded.addActionListener(e -> JOptionPane.showMessageDialog(this,String.join("\n\n",PvpCatalog.EXCLUDED),
            "Never train these skills",JOptionPane.WARNING_MESSAGE));
        add(excluded);
        JButton gear=new JButton("Eligible pure gear");
        gear.addActionListener(e -> {
            JTextArea content=new JTextArea(PvpGear.suggestions(snapshot,config),14,30);
            content.setEditable(false);content.setLineWrap(true);content.setWrapStyleWord(true);
            JOptionPane.showMessageDialog(this,new JScrollPane(content),"Gear suggestions",JOptionPane.INFORMATION_MESSAGE);
        });
        add(gear);

        filter.addActionListener(e -> rebuild());
        list.addListSelectionListener(e -> { if(!e.getValueIsAdjusting()) selectTask(); });
        locations.addActionListener(e -> refreshDetail());
        travelButton.addActionListener(e -> {
            PvpTask task=list.getSelectedValue();PvpTask.Waypoint wp=(PvpTask.Waypoint)locations.getSelectedItem();
            if(task!=null && wp!=null && !busy)plugin.requestTravel(task,wp);
        });
        stopButton.addActionListener(e -> plugin.stopTravel());
        wikiButton.addActionListener(e -> {
            PvpTask task=list.getSelectedValue();
            if(task!=null)LinkBrowser.browse("https://oldschool.runescape.wiki/w/"+task.reference);
        });
        rebuild();
        update(null,safety,"Waiting for login",false,"Trainer idle",false,null,null,"Waiting for login",null,"","XP lamps: ready");
    }

    private boolean visible(PvpTask task)
    {
        if(task.members && config.membership()!=PvpBuildConfig.Membership.MEMBERS)return false;
        if(PvpSprintPolicy.active(config)&&!PvpSprintPolicy.allowedTask(task))return false;
        if(!PvpSprintPolicy.active(config)&&task.id.startsWith("sprint"))return false;
        int idx=filter.getSelectedIndex();
        return idx==0 || idx==1 && task.category==PvpTask.Category.QUEST || idx==2 && task.category==PvpTask.Category.COMBAT
            || idx==3 && task.category==PvpTask.Category.REQUIREMENT || idx==4 && task.category==PvpTask.Category.MONEY;
    }

    private void rebuild()
    {
        PvpTask old=list.getSelectedValue();
        List<PvpTask> visible=new ArrayList<>();
        for(PvpTask t:PvpCatalog.TASKS)if(visible(t))visible.add(t);
        model.clear();
        for(PvpTask t:visible)model.addElement(t);
        if(old!=null && visible.contains(old))list.setSelectedValue(old,false);
        else if(!model.isEmpty())list.setSelectedIndex(0);
        else selectTask();
    }

    private void selectRecommended()
    {
        PvpTask next=PvpProgress.recommend(snapshot,config);
        if(next==null)return;
        if(!visible(next))filter.setSelectedIndex(0);
        list.setSelectedValue(next,true);
    }

    private void selectTask()
    {
        PvpTask task=list.getSelectedValue();
        locations.removeAllItems();
        if(task!=null)for(PvpTask.Waypoint wp:task.waypoints)locations.addItem(wp);
        refreshDetail();
    }

    private void confirmPrayer()
    {
        PvpProgress.PrayerAcknowledgement confirmed=pendingPrayer;
        if(confirmed==null)return;
        String message="Prayer XP increased from "+String.format("%,d",confirmed.before)+" to "
            +String.format("%,d",confirmed.after)+" (+"+String.format("%,d",confirmed.after-confirmed.before)+").\n\n"
            +"Accept this exact Prayer XP for the current account?\n"
            +"This cannot remove XP or lower your Prayer level.\n"
            +"Attack and Defence baselines stay unchanged.\n"
            +"Any further Prayer XP increase will stop progression again.";
        if(JOptionPane.showConfirmDialog(this,message,"Acknowledge accidental Prayer XP",
            JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION) {
            acceptPrayer.setEnabled(false);
            plugin.acknowledgePrayerXp(confirmed);
        }
    }

    void update(PvpProgress.Snapshot newSnapshot,String newSafety,String travelStatus,boolean travelling,String newTrainerStatus,boolean trainerActive,PvpTask autoTask,PvpTask.Waypoint autoWaypoint,String progressionStatus,PvpProgress.PrayerAcknowledgement acknowledgement,String acknowledgementStatus,String xpLampStatus)
    {
        snapshot=newSnapshot;safety=newSafety;busy=travelling;training=trainerActive;
        pendingPrayer=acknowledgement;
        acceptPrayer.setVisible(acknowledgement!=null);
        acceptPrayer.setEnabled(acknowledgement!=null);
        prayerStatus.setVisible(!acknowledgementStatus.isEmpty());
        prayerStatus.setText(html(acknowledgementStatus));
        lampStatus.setText(html(config.autoXpLamps()&&config.autoAdvance()?xpLampStatus:"XP lamps: paused"));
        boolean sprintMode=PvpSprintPolicy.active(config);
        boolean automatic=config.autoAdvance();
        updatingMode=true; autoAdvance.setSelected(automatic); updatingMode=false;
        selectNext.setEnabled(!automatic);
        autoStatus.setText(html(automatic?progressionStatus:"Auto progression paused"));
        trainerStatus.setText(html(newTrainerStatus));
        stopTrainer.setEnabled(training);
        if(lastMode!=config.membership()||lastSprint!=sprintMode){lastMode=config.membership();lastSprint=sprintMode;updatingMode=true;modeSelect.setSelectedItem(lastMode);sprint.setSelected(sprintMode);updatingMode=false;rebuild();}
        if(automatic&&autoTask!=null&&(autoTask!=lastAutoTask||autoWaypoint!=lastAutoWaypoint)) {
            if(!visible(autoTask))filter.setSelectedIndex(0);
            list.setSelectedValue(autoTask,true);
            if(autoWaypoint!=null)locations.setSelectedItem(autoWaypoint);
        }
        lastAutoTask=automatic?autoTask:null;lastAutoWaypoint=automatic?autoWaypoint:null;
        mode.setText("Mode: "+config.membership()+"  |  v"+KspPvpAccountBuilderPlugin.VERSION);
        if(snapshot==null) {
            stats.setText("Log in to read account");
            lock.setText(html(newSafety));funding.setText(" ");suggestion.setText(" ");supplyAdvice.setText(" ");
        } else {
            stats.setText(html("Combat: "+snapshot.combat+(sprintMode?" (no configured ceiling)":"/"+config.combatCap())+
                "<br>STR "+level(Skill.STRENGTH)+"/"+PvpProgress.target(Skill.STRENGTH,config)+" · RNG "+level(Skill.RANGED)+"/"+PvpProgress.target(Skill.RANGED,config)+
                "<br>MAG "+level(Skill.MAGIC)+"/"+config.magic()+" · HP "+level(Skill.HITPOINTS)+
                "<br>ATK "+level(Skill.ATTACK)+" · DEF "+level(Skill.DEFENCE)+" · PRAY "+level(Skill.PRAYER)));
            lock.setText(html(snapshot.guard.isEmpty()?"Protected XP monitor: active":snapshot.guard));
            lock.setForeground(snapshot.guard.isEmpty()?new Color(130,210,140):Color.ORANGE);
            PvpCashBalance cash=snapshot.cash;
            funding.setText(html("Inventory GP: "+String.format("%,d",cash.carried)
                +"<br>Bank GP: "+(cash.bankKnown?String.format("%,d",cash.banked)+" (last synced)":"Unknown – open bank")
                +"<br>"+(cash.bankKnown?"Total GP: ":"Known GP: ")+String.format("%,d",cash.total())
                +(sprintMode?" (self-funded)":" / "+String.format("%,d",config.cashGoal()))));
            supplyAdvice.setText(sprintMode?html(PvpSprintPolicy.advice(snapshot)):"");

            PvpTask next=PvpProgress.recommend(snapshot,config);
            suggestion.setText(html(next==null?"No ready progression task":(automatic&&autoTask!=null?"Active: "+autoTask.name:"Next: "+next.name)+(sprintMode?"<br>Batch target: "+PvpSprintPolicy.nextMilestone(snapshot):"")));
        }
        route.setText(html(travelStatus+(newSafety.isEmpty()?"":"<br>"+newSafety)));
        list.repaint();
        refreshDetail();
    }

    private int level(Skill skill){return snapshot.level(skill);}
    private static String html(String s){return "<html><body style='width:180px'>"+s+"</body></html>";}

    private void refreshDetail()
    {
        PvpTask task=list.getSelectedValue();
        if(task==null){details.setText("");travelButton.setEnabled(false);wikiButton.setEnabled(false);startTrainer.setEnabled(false);return;}
        PvpProgress.Result result=PvpProgress.evaluate(task,snapshot,config);
        StringBuilder text=new StringBuilder(task.name).append("\n").append(result.status).append(": ").append(result.detail).append("\n\n");
        if(!task.levels.isEmpty() || !task.prerequisites.isEmpty()) text.append("Requirements\n");
        task.levels.forEach((skill,lvl)->text.append("• ").append(skill.getName()).append(" ").append(lvl)
            .append(snapshot==null?"":" (you: "+snapshot.level(skill)+")").append("\n"));
        task.prerequisites.forEach(q->text.append("• ").append(q.getName())
            .append(snapshot!=null && snapshot.completed.contains(q)?" (done)":" (required)").append("\n"));
        text.append("\nReward / XP\n").append(task.reward).append("\n\nWhat to do\n").append(task.instructions)
            .append("\n\nSuggested companion\n").append(task.companion).append("\nManual configuration only; never auto-starts other plugins.");
        PvpTask.Waypoint destination=(PvpTask.Waypoint)locations.getSelectedItem();
        if(destination!=null)text.append("\n\nDestination: ").append(destination.point.getX()).append(", ").append(destination.point.getY()).append(", plane ").append(destination.point.getPlane());
        String current=text.toString();
        // Keep scroll position when the user is reading; do not reset unchanged content every tick.
        if(!Objects.equals(lastDetails,current)) {
            int caret=details.getCaretPosition();details.setText(current);
            details.setCaretPosition(Math.min(caret,current.length()));
            lastDetails=current;
        }
        travelButton.setEnabled(!config.autoAdvance() && !busy && !training && safety.isEmpty() && result.status==PvpProgress.Status.READY && destination!=null);
        stopButton.setEnabled(busy);
        startTrainer.setEnabled(!config.autoAdvance()&&!busy&&!training&&safety.isEmpty()&&PvpSprintPolicy.active(config)
            &&result.status==PvpProgress.Status.READY&&(task.id.equals("gemrange")||task.id.equals("gemstrength")));
        wikiButton.setEnabled(true);
    }
}
