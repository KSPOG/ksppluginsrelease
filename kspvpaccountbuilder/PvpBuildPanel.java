package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import javax.swing.text.DefaultCaret;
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
    private static final Color GREEN=new Color(130,210,140);
    private static final Color GOLD=new Color(232,215,179);
    private static final Color MUTED=new Color(165,165,165);
    private final JLabel mode=new JLabel();
    private final JTabbedPane tabs=new JTabbedPane();
    private final JLabel currentTask=new JLabel();
    private final JLabel destinationStatus=new JLabel();
    private final JLabel batchStatus=new JLabel();
    private final JLabel activeInstructions=new JLabel();
    private final JButton viewTask=new JButton("View active task");
    private final JButton showActivePath=new JButton("Show active path");
    private final JButton stopAllTravel=new JButton("Hide path");
    private final JButton stopAllTrainer=new JButton("Stop trainer");
    private final JComboBox<PvpBuildConfig.Membership> modeSelect=new JComboBox<>(PvpBuildConfig.Membership.values());
    private boolean updatingMode;
    private final JCheckBox sprint=new JCheckBox("Membership sprint");
    private final JCheckBox autoAdvance=new JCheckBox("Auto advance tasks");
    private final JCheckBox questGuide=new JCheckBox("Quest-priority guide");
    private final JLabel questCount=new JLabel();
    private final JLabel detailHeading=new JLabel();
    private final JLabel detailState=new JLabel();
    private final JLabel detailTarget=new JLabel();
    private final JButton viewActiveFromDetails=new JButton("Open active task");
    private final JPanel taskCards=new JPanel(new java.awt.CardLayout());
    private final JButton inspectTask=new JButton("Open selected task");
    private final JButton pinQuest=new JButton("Follow quest requirements");
    private final JButton helperStep=new JButton("Show Quest Helper path");
    private final JLabel autoStatus=new JLabel();
    private final JButton selectNext=new JButton("Select recommended");
    private PvpTask lastAutoTask;
    private int lastAutoGoal,trainerGoal;
    private Skill trainerSkill;
    private PvpTask recommendedTask;
    private PvpTask displayedTask;
    private boolean changingSelection;
    private PvpTask.Waypoint lastAutoWaypoint;
    private final JLabel supplyAdvice=new JLabel();
    private final JLabel shopSummary=new JLabel();
    private final QuietTextArea shopping=new QuietTextArea(18,16);
    private final JButton viewShopping=new JButton("View shopping list");
    private final JButton shopSelected=new JButton("Shop for selected task");
    private final JButton followActiveShop=new JButton("Follow active task");
    private PvpTask shopOverride,activeTask;
    private final JTextField taskSearch=new JTextField();
    private final JButton startTrainer=new JButton("Start optional crab trainer");
    private final JButton stopTrainer=new JButton("Stop trainer");
    private final JLabel trainerStatus=new JLabel();
    private boolean training,lastSprint;
    private final JLabel stats=new JLabel();
    private final JLabel lock=new JLabel();
    private final JLabel preventiveStatus=new JLabel();
    private final JButton acceptXp=new JButton("Accept accidental XP");
    private final JLabel xpAcknowledgementStatus=new JLabel();
    private final JLabel lampStatus=new JLabel();
    private PvpProgress.XpAcknowledgement pendingXp;
    private final JLabel funding=new JLabel();
    
    private final DefaultListModel<PvpTask> model=new DefaultListModel<>();
    private final JList<PvpTask> list=new JList<>(model);
    private final JComboBox<String> filter=new JComboBox<>(new String[]{"All tasks","Quests","Combat training","Quest skills","Money makers","Ready quests"});
    private final JComboBox<PvpTask.Waypoint> locations=new JComboBox<>();
    private final QuietTextArea details=new QuietTextArea(10,16);
    private final JButton travelButton=new JButton("Show path");
    private final JButton stopButton=new JButton("Hide path");
    private final JButton wikiButton=new JButton("Open Wiki guide");
    private final JLabel route=new JLabel();
    private PvpProgress.Snapshot snapshot;
    private String safety="Waiting for login",detailXpSafety="XP blocker: waiting for login";
    private boolean busy;
    private PvpBuildConfig.Membership lastMode;
    private String lastDetails="";

    PvpBuildPanel(KspPvpAccountBuilderPlugin plugin,PvpBuildConfig config)
    {
        super();
        this.plugin=plugin;this.config=config;
        setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));
        setBorder(new EmptyBorder(8,5,8,5));
        setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel title=new JLabel("PvP Account Builder");
        title.setFont(title.getFont().deriveFont(Font.BOLD,15f));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        add(title);mode.setForeground(MUTED);add(mode);
        add(Box.createVerticalStrut(6));
        JPanel overview=column();
        JPanel tasks=column();
        JPanel shop=column();
        tabs.addTab("Overview",overview);
        tabs.addTab("Tasks",tasks);
        tabs.addTab("Shop",shop);
        tabs.setAlignmentX(Component.LEFT_ALIGNMENT);
        add(tabs);

        JPanel settings=section("Build settings");
        put(settings,modeSelect,sprint,autoAdvance,questGuide);
        questGuide.setSelected(config.questGuide());
        questGuide.addActionListener(e -> {if(!updatingMode)plugin.setQuestGuide(questGuide.isSelected(),null);});
        overview.add(settings);
        autoAdvance.setSelected(config.autoAdvance());
        autoAdvance.addActionListener(e -> {if(!updatingMode)plugin.setAutoAdvance(autoAdvance.isSelected());});
        sprint.setSelected(PvpSprintPolicy.active(config));
        sprint.addActionListener(e -> {if(!updatingMode)plugin.setSprint(sprint.isSelected());});
        modeSelect.setSelectedItem(config.membership());
        modeSelect.addActionListener(e -> {if(!updatingMode)plugin.setMembership((PvpBuildConfig.Membership)modeSelect.getSelectedItem());});
        JPanel active=section("Current task");
        currentTask.setForeground(GOLD);
        currentTask.setFont(currentTask.getFont().deriveFont(Font.BOLD,13f));
        autoStatus.setForeground(GREEN);
        destinationStatus.setForeground(MUTED);
        batchStatus.setForeground(GREEN);
        activeInstructions.setForeground(MUTED);
        viewTask.addActionListener(e -> showActiveTask());
        showActivePath.addActionListener(e -> {if(lastAutoTask!=null&&lastAutoWaypoint!=null)plugin.requestTravel(lastAutoTask,lastAutoWaypoint);});
        put(active,currentTask,destinationStatus,batchStatus,autoStatus,activeInstructions,showActivePath,viewTask);
        overview.add(active);
        JPanel actions=section("Activity");
        stopAllTravel.addActionListener(e -> plugin.stopTravel());
        stopAllTrainer.addActionListener(e -> plugin.stopTrainer());
        put(actions,route,stopAllTravel,trainerStatus,stopAllTrainer,lampStatus);
        overview.add(actions);
        JPanel account=section("Account");
        put(account,stats,lock,preventiveStatus,acceptXp,xpAcknowledgementStatus);
        overview.add(account);
        acceptXp.setVisible(false);xpAcknowledgementStatus.setVisible(false);
        acceptXp.addActionListener(e -> confirmXp());
        JPanel money=section("Training budget");
        put(money,funding,supplyAdvice,shopSummary,viewShopping);
        overview.add(money);
        viewShopping.addActionListener(e -> tabs.setSelectedIndex(2));
        JPanel shoppingCard=section("Suggested purchases");
        shopping.setEditable(false);shopping.setLineWrap(true);shopping.setWrapStyleWord(true);
        shopping.setBackground(getBackground());
        ((DefaultCaret)shopping.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        JScrollPane shopScroll=new JScrollPane(shopping);
        shopScroll.setPreferredSize(new Dimension(175,420));
        shopScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,420));
        put(shoppingCard,followActiveShop,shopScroll);
        followActiveShop.addActionListener(e -> {shopOverride=null;refreshShopping();});
        JButton copyShopping=new JButton("Copy shopping list");
        copyShopping.addActionListener(e -> {
            try {java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(shopping.getText()),null);}
            catch(RuntimeException ex){JOptionPane.showMessageDialog(this,"Clipboard unavailable.");}
        });
        put(shoppingCard,copyShopping);
        shop.add(shoppingCard);
        selectNext.addActionListener(e -> selectRecommended());
        JPanel browserPage=column(),detailPage=column();
        taskCards.setAlignmentX(Component.LEFT_ALIGNMENT);
        taskCards.add(browserPage,"list");
        taskCards.add(detailPage,"detail");
        tasks.add(taskCards);
        JPanel browser=section("Quest & task directory");
        taskSearch.setToolTipText("Search by task or quest name");
        taskSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void insertUpdate(javax.swing.event.DocumentEvent e){rebuild();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){rebuild();}
            public void changedUpdate(javax.swing.event.DocumentEvent e){rebuild();}
        });
        put(browser,filter,taskSearch,questCount,selectNext);
        browserPage.add(browser);
        inspectTask.addActionListener(e -> showTaskDetail());

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setVisibleRowCount(12);
        list.setFixedCellHeight(25);
        list.addMouseListener(new java.awt.event.MouseAdapter(){
            @Override public void mouseClicked(java.awt.event.MouseEvent e){
                int index=list.locationToIndex(e.getPoint());
                if(index>=0&&list.getCellBounds(index,index).contains(e.getPoint())&&e.getButton()==java.awt.event.MouseEvent.BUTTON1)
                    showTaskDetail();
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"openTask");
        list.getActionMap().put("openTask",new AbstractAction(){public void actionPerformed(java.awt.event.ActionEvent e){showTaskDetail();}});
        list.setCellRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> l,Object value,int index,boolean selected,boolean focus){
                JLabel label=(JLabel)super.getListCellRendererComponent(l,value,index,selected,focus);
                PvpTask t=(PvpTask)value;
                PvpProgress.Status status=PvpProgress.evaluate(t,snapshot,config).status;
                label.setText((status==PvpProgress.Status.COMPLETE?"✓  ":status==PvpProgress.Status.LOCKED?"–  ":t==lastAutoTask?"▶  ":"●  ")+t.name);
                label.setBorder(new EmptyBorder(3,5,3,3));
                if(!selected){
                    label.setForeground(status==PvpProgress.Status.COMPLETE?GREEN:status==PvpProgress.Status.LOCKED?MUTED:GOLD);
                    label.setOpaque(true);
                    label.setBackground(index%2==0?new Color(39,39,39):new Color(47,47,47));
                }
                label.setToolTipText(t.name+" · "+status);
                return label;
            }
        });
        JScrollPane listScroll=new JScrollPane(list);
        listScroll.setPreferredSize(new Dimension(175,320));
        listScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,320));
        put(browser,listScroll,inspectTask);
        details.setEditable(false);details.setLineWrap(true);details.setWrapStyleWord(true);
        details.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,12));
        details.setBackground(getBackground());
        details.setBorder(new EmptyBorder(4,4,4,4));
        ((DefaultCaret)details.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        JScrollPane detailScroll=new JScrollPane(details);
        detailScroll.setPreferredSize(new Dimension(175,330));
        detailScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,330));
        JButton back=new JButton("‹  All quests / tasks");
        back.addActionListener(e -> ((java.awt.CardLayout)taskCards.getLayout()).show(taskCards,"list"));
        detailHeading.setForeground(GOLD);
        detailHeading.setFont(detailHeading.getFont().deriveFont(Font.BOLD,14f));
        JPanel guide=column();
        detailTarget.setForeground(GREEN);
        detailTarget.setName("trainingTarget");
        detailTarget.setFont(detailTarget.getFont().deriveFont(Font.BOLD,12f));
        viewActiveFromDetails.addActionListener(e -> showActiveTask());
        put(guide,back,detailHeading,detailState,detailTarget,viewActiveFromDetails,detailScroll);
        detailPage.add(guide);
        JPanel controls=section("Destination & controls");
        put(controls,pinQuest,locations,travelButton,helperStep,stopButton,startTrainer,stopTrainer,shopSelected,wikiButton);
        pinQuest.addActionListener(e -> {if(list.getSelectedValue()!=null)plugin.setQuestGuide(true,list.getSelectedValue());});
        helperStep.addActionListener(e -> plugin.showQuestHelperStep(list.getSelectedValue()));
        shopSelected.addActionListener(e -> {
            shopOverride=list.getSelectedValue();refreshShopping();tabs.setSelectedIndex(2);
        });
        detailPage.add(controls);
        startTrainer.addActionListener(e -> plugin.startTrainer(list.getSelectedValue()));
        stopTrainer.addActionListener(e -> plugin.stopTrainer());
        JButton excluded=new JButton("Protected XP rules");
        excluded.addActionListener(e -> JOptionPane.showMessageDialog(this,String.join("\n\n",PvpCatalog.EXCLUDED),
            "Never train these skills",JOptionPane.WARNING_MESSAGE));
        JPanel reference=section("Reference");
        JButton review=new JButton("Other quests / exclusions");
        review.addActionListener(e -> {
            JTextArea content=new JTextArea(PvpQuestReview.describe(snapshot,config),18,31);
            content.setEditable(false);content.setLineWrap(true);content.setWrapStyleWord(true);content.setCaretPosition(0);
            JOptionPane.showMessageDialog(this,new JScrollPane(content),"Unlisted quests — not recommended",JOptionPane.INFORMATION_MESSAGE);
        });
        put(reference,excluded,review);
        JButton gear=new JButton("Eligible pure gear");
        gear.addActionListener(e -> {
            JTextArea content=new JTextArea(PvpGear.suggestions(snapshot,config),14,30);
            content.setEditable(false);content.setLineWrap(true);content.setWrapStyleWord(true);
            JOptionPane.showMessageDialog(this,new JScrollPane(content),"Gear suggestions",JOptionPane.INFORMATION_MESSAGE);
        });
        put(reference,gear);
        browserPage.add(reference);

        filter.addActionListener(e -> rebuild());
        list.addListSelectionListener(e -> { if(!e.getValueIsAdjusting()&&!changingSelection) selectTask(); });
        locations.addActionListener(e -> {if(!changingSelection)refreshDetail();});
        travelButton.addActionListener(e -> {
            PvpTask task=list.getSelectedValue();PvpTask.Waypoint wp=(PvpTask.Waypoint)locations.getSelectedItem();
            if(task!=null && wp!=null && !training)plugin.requestTravel(task,wp);
        });
        stopButton.addActionListener(e -> plugin.stopTravel());
        wikiButton.addActionListener(e -> {
            PvpTask task=list.getSelectedValue();
            if(task!=null)LinkBrowser.browse("https://oldschool.runescape.wiki/w/"+task.reference);
        });
        rebuild();
        update(null,safety,"Waiting for login",false,"Trainer idle",false,null,0,null,null,0,"Waiting for login",null,"","XP lamps: ready","XP blocker: waiting for login");
    }

    private boolean visible(PvpTask task)
    {
        if(task.members && config.membership()!=PvpBuildConfig.Membership.MEMBERS)return false;
        // Sprint deliberately limits automatic progression, not the available quest browser.
        if(PvpSprintPolicy.active(config)&&!config.questGuide()&&task.category!=PvpTask.Category.QUEST&&!PvpSprintPolicy.allowedTask(task))return false;
        if(!PvpSprintPolicy.active(config)&&!config.questGuide()&&task.id.startsWith("sprint"))return false;
        String search=taskSearch.getText().trim().toLowerCase(java.util.Locale.ROOT);
        if(!search.isEmpty()&&!task.name.toLowerCase(java.util.Locale.ROOT).contains(search))return false;
        int idx=filter.getSelectedIndex();
        return idx==0 || idx==1 && task.category==PvpTask.Category.QUEST || idx==2 && task.category==PvpTask.Category.COMBAT
            || idx==3 && task.category==PvpTask.Category.REQUIREMENT || idx==4 && task.category==PvpTask.Category.MONEY
            || idx==5&&task.category==PvpTask.Category.QUEST&&PvpProgress.evaluate(task,snapshot,config).status==PvpProgress.Status.READY;
    }

    private void rebuild()
    {
        PvpTask old=list.getSelectedValue();
        List<PvpTask> visible=new ArrayList<>();
        for(PvpTask t:PvpCatalog.TASKS)if(visible(t))visible.add(t);
        if(activeTask!=null&&!PvpCatalog.TASKS.contains(activeTask)&&visible(activeTask))visible.add(0,activeTask);
        changingSelection=true;
        try {
            model.clear();
            for(PvpTask t:visible)model.addElement(t);
            if(old!=null && visible.contains(old))list.setSelectedValue(old,false);
            else if(!model.isEmpty())list.setSelectedIndex(0);
        } finally {changingSelection=false;}
        selectTask();
    }

    private void showTaskDetail(){
        if(list.getSelectedValue()==null)return;
        ((java.awt.CardLayout)taskCards.getLayout()).show(taskCards,"detail");
    }

    private void selectRecommended()
    {
        PvpTask next=recommendedTask;
        if(next==null)return;
        if(!visible(next)){taskSearch.setText("");filter.setSelectedIndex(0);}
        if(!model.contains(next))rebuild();
        list.setSelectedValue(next,true);
        showTaskDetail();
    }

    private void showActiveTask()
    {
        PvpTask active=lastAutoTask!=null?lastAutoTask:recommendedTask;
        if(active==null)return;
        if(!visible(active)){taskSearch.setText("");filter.setSelectedIndex(0);}
        tabs.setSelectedIndex(1);
        if(!model.contains(active))rebuild();
        list.setSelectedValue(active,true); // Explicit user action only.
        showTaskDetail();
        if(lastAutoTask==active&&lastAutoWaypoint!=null)locations.setSelectedItem(lastAutoWaypoint);
    }

    private void selectTask()
    {
        PvpTask task=list.getSelectedValue();
        if(task!=displayedTask) {
            displayedTask=task;
            changingSelection=true;
            try {
                locations.removeAllItems();
                if(task!=null)for(PvpTask.Waypoint wp:task.waypoints)locations.addItem(wp);
            } finally {changingSelection=false;}
        }
        refreshDetail();
    }

    private static JPanel column()
    {
        JPanel panel=new JPanel();
        panel.setLayout(new BoxLayout(panel,BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(4,3,4,3));
        return panel;
    }

    private static JPanel section(String name)
    {
        JPanel panel=column();
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,new Color(72,72,72)),new EmptyBorder(6,1,7,1)));
        JLabel heading=new JLabel(name);
        heading.setForeground(GOLD);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD,12f));
        put(panel,heading);
        return panel;
    }

    private static void put(JPanel parent,JComponent... components)
    {
        for(JComponent c:components) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            if(c instanceof JButton||c instanceof JComboBox||c instanceof JCheckBox||c instanceof JTextField) {
                int height=c.getPreferredSize().height;
                c.setMinimumSize(new Dimension(0,height));
                c.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
                if(c instanceof JComboBox||c instanceof JTextField)c.setPreferredSize(new Dimension(168,height));
            }
            parent.add(c);
        }
    }

    private static void label(JLabel label,String value)
    {
        if(!Objects.equals(label.getText(),value))label.setText(value);
    }

    /** During a model refresh, Swing's caret must not scroll an enclosing RuneLite viewport. */
    static final class QuietTextArea extends JTextArea
    {
        private boolean updating;
        QuietTextArea(int rows,int columns){super(rows,columns);}
        void replaceQuietly(String text) {
            if(Objects.equals(getText(),text))return;
            JViewport viewport=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,this);
            Point position=viewport==null?null:viewport.getViewPosition();
            updating=true;
            try {
                setText(text);
                if(viewport!=null&&position!=null&&!position.equals(viewport.getViewPosition()))
                    viewport.setViewPosition(position);
            } finally {updating=false;}
        }
        @Override public void scrollRectToVisible(Rectangle r){if(!updating)super.scrollRectToVisible(r);}
    }

    private void confirmXp()
    {
        PvpProgress.XpAcknowledgement confirmed=pendingXp;
        if(confirmed==null)return;
        String skill=confirmed.skill.getName();
        int oldLevel=net.runelite.api.Experience.getLevelForXp(confirmed.before);
        int newLevel=net.runelite.api.Experience.getLevelForXp(confirmed.after);
        String message=skill+" XP increased from "+String.format("%,d",confirmed.before)+" to "
            +String.format("%,d",confirmed.after)+" (+"+String.format("%,d",confirmed.after-confirmed.before)+").\n"
            +"Level: "+oldLevel+" → "+newLevel+".\n\n"
            +"Accept this exact XP for the current account?\n"
            +"This cannot remove XP or lower your level.\n"
            +"Other protected skill baselines stay unchanged.\n"
            +"Any further protected XP increase will stop progression again.";
        if(JOptionPane.showConfirmDialog(this,message,"Acknowledge accidental "+skill+" XP",
            JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION) {
            acceptXp.setEnabled(false);
            plugin.acknowledgeProtectedXp(confirmed);
        }
    }

    void update(PvpProgress.Snapshot newSnapshot,String newSafety,String travelStatus,boolean travelling,String newTrainerStatus,boolean trainerActive,Skill activeTrainerSkill,int activeTrainerGoal,PvpTask autoTask,PvpTask.Waypoint autoWaypoint,int autoGoal,String progressionStatus,PvpProgress.XpAcknowledgement acknowledgement,String acknowledgementStatus,String xpLampStatus,String xpBlockerStatus)
    {
        snapshot=newSnapshot;safety=newSafety;busy=travelling;training=trainerActive;
        trainerSkill=activeTrainerSkill;trainerGoal=activeTrainerGoal;
        detailXpSafety=xpBlockerStatus;
        label(preventiveStatus,html(xpBlockerStatus));
        pendingXp=acknowledgement;
        if(acknowledgement!=null)acceptXp.setText("Accept "+acknowledgement.skill.getName()+" XP");
        acceptXp.setVisible(acknowledgement!=null);
        acceptXp.setEnabled(acknowledgement!=null);
        xpAcknowledgementStatus.setVisible(!acknowledgementStatus.isEmpty());
        label(xpAcknowledgementStatus,html(acknowledgementStatus));
        label(lampStatus,html(config.autoXpLamps()&&config.autoAdvance()?xpLampStatus:"XP lamps: paused"));
        boolean sprintMode=PvpSprintPolicy.active(config);
        boolean automatic=config.autoAdvance();
        updatingMode=true; autoAdvance.setSelected(automatic);questGuide.setSelected(config.questGuide()); updatingMode=false;
        selectNext.setEnabled(true);
        label(autoStatus,html(automatic?progressionStatus:"Auto progression paused"));
        label(trainerStatus,html(newTrainerStatus));
        stopTrainer.setEnabled(training);stopAllTrainer.setEnabled(training);
        stopButton.setEnabled(busy);stopAllTravel.setEnabled(busy);
        if(lastMode!=config.membership()||lastSprint!=sprintMode){lastMode=config.membership();lastSprint=sprintMode;updatingMode=true;modeSelect.setSelectedItem(lastMode);sprint.setSelected(sprintMode);updatingMode=false;rebuild();}
        // Follow the active task only on the overview. Never change the user's task-browser
        // selection, filter, tab or scroll position on a background tick.
        if(automatic&&autoTask!=null&&tabs.getSelectedIndex()==0&&visible(autoTask)
            &&(autoTask!=lastAutoTask||autoWaypoint!=lastAutoWaypoint)) {
            list.setSelectedValue(autoTask,false);
            if(autoWaypoint!=null&&!Objects.equals(locations.getSelectedItem(),autoWaypoint))locations.setSelectedItem(autoWaypoint);
        }
        lastAutoTask=automatic?autoTask:null;lastAutoWaypoint=automatic?autoWaypoint:null;lastAutoGoal=automatic?autoGoal:0;
        showActivePath.setEnabled(lastAutoTask!=null&&lastAutoWaypoint!=null&&!training&&safety.isEmpty());
        label(mode,"v"+KspPvpAccountBuilderPlugin.VERSION+" · "+config.membership());
        recommendedTask=PvpProgress.recommend(snapshot,config);
        PvpTask active=automatic&&autoTask!=null?autoTask:recommendedTask;
        label(currentTask,html(active==null?"No ready task":active.name));
        PvpTask.Waypoint primary=automatic&&autoTask!=null&&autoWaypoint!=null?autoWaypoint:active==null||active.waypoints.isEmpty()?null:active.waypoints.get(0);
        label(destinationStatus,html(primary==null?"":primary.label));
        updateTrainingTarget(batchStatus,active,true);
        label(activeInstructions,html(active==null?"":active.companion));
        viewTask.setEnabled(active!=null);selectNext.setEnabled(recommendedTask!=null);
        PvpTask previousActive=activeTask;activeTask=active;
        if(active!=previousActive&&active!=null&&!PvpCatalog.TASKS.contains(active)&&tabs.getSelectedIndex()==0)rebuild();
        int totalQuests=0,doneQuests=0,readyQuests=0;
        for(PvpTask q:PvpCatalog.TASKS)if(q.quest!=null&&(config.membership()==PvpBuildConfig.Membership.MEMBERS||!q.members)){
            totalQuests++;
            PvpProgress.Status state=PvpProgress.evaluate(q,snapshot,config).status;
            if(state==PvpProgress.Status.COMPLETE)doneQuests++;
            else if(state==PvpProgress.Status.READY)readyQuests++;
        }
        label(questCount,html(doneQuests+"/"+totalQuests+" done · "+readyQuests+" ready"));
        refreshShopping();
        // Keep a live ready-quest filter current without rebuilding an unchanged list.
        if(filter.getSelectedIndex()==5) {
            List<PvpTask> ready=new ArrayList<>();
            for(PvpTask t:PvpCatalog.TASKS)if(visible(t))ready.add(t);
            if(!java.util.Collections.list(model.elements()).equals(ready))rebuild();
        }
        if(snapshot==null) {
            label(stats,"Log in to read account");
            label(lock,html(newSafety));label(funding," ");label(supplyAdvice," ");
        } else {
            label(stats,html("Combat: "+snapshot.combat+(sprintMode?" (no configured ceiling)":"/"+config.combatCap())+
                "<br>STR "+level(Skill.STRENGTH)+"/"+PvpProgress.target(Skill.STRENGTH,config)+" · RNG "+level(Skill.RANGED)+"/"+PvpProgress.target(Skill.RANGED,config)+
                "<br>MAG "+level(Skill.MAGIC)+"/"+config.magic()+" · HP "+level(Skill.HITPOINTS)+
                "<br>ATK "+level(Skill.ATTACK)+" · DEF "+level(Skill.DEFENCE)+" · PRAY "+level(Skill.PRAYER)));
            label(lock,html(snapshot.guard.isEmpty()?"Protected XP monitor: active":snapshot.guard));
            lock.setForeground(snapshot.guard.isEmpty()?new Color(130,210,140):Color.ORANGE);
            PvpCashBalance cash=snapshot.cash;
            label(funding,html("<b>"+(cash.bankKnown?"Total: ":"Known: ")+String.format("%,d",cash.total())+" GP</b>"
                +(sprintMode?"":" / "+String.format("%,d",config.cashGoal()))
                +"<br>Inventory: "+String.format("%,d",cash.carried)
                +"<br>Bank: "+(cash.bankKnown?String.format("%,d",cash.banked)+(snapshot.cash.bankLive?" (live)":" (last sync)"):"Unknown — open bank")));
            label(supplyAdvice,sprintMode?html(PvpSprintPolicy.advice(snapshot)):"");
        }
        label(route,html(travelStatus+(newSafety.isEmpty()?"":"<br>"+newSafety)));
        list.repaint();
        refreshDetail();
    }

    private void refreshShopping()
    {
        PvpTask context=activeTask;
        if(config.questGuide()&&activeTask!=null&&activeTask.category==PvpTask.Category.MONEY){
            PvpTask planned=PvpQuestGuide.plannedQuest(snapshot,config);
            if(planned!=null)context=planned;
        }
        PvpShoppingPlan plan=PvpShoppingPlan.recommend(snapshot,config,context);
        label(shopSummary,html(plan.summary()));
        PvpTask selected=shopOverride==null?context:shopOverride;
        PvpShoppingPlan displayed=shopOverride==null?plan:PvpShoppingPlan.recommend(snapshot,config,selected);
        String materials=selected==null||selected.quest==null?"":PvpQuestItems.checklist(selected);
        String sales=snapshot==null?"":snapshot.supplies.sales.details();
        shopping.replaceQuietly(displayed.details()+(materials.isEmpty()?"":"\n\nQUEST MATERIALS — "+selected.name+"\n"+materials)+(sales.isEmpty()?"":"\n\n"+sales));
        followActiveShop.setEnabled(shopOverride!=null);
    }

    private int level(Skill skill){return snapshot.level(skill);}
    private static String html(String s){return "<html><body style='width:155px'>"+s+"</body></html>";}

    /** Both tabs show the same armed milestone, not the overall build cap or the other skill. */
    private void updateTrainingTarget(JLabel targetLabel,PvpTask task,boolean overview)
    {
        int goal=displayTrainingGoal(task);
        boolean actualTask=task!=null&&task==lastAutoTask&&lastAutoGoal>0;
        boolean actualTrainer=training&&task!=null&&PvpAutoProgress.crab(task)&&task.trainingSkill==trainerSkill&&trainerGoal>0;
        boolean show=task!=null&&task.trainingSkill!=null&&task.category!=PvpTask.Category.MONEY;
        targetLabel.setVisible(show);
        if(!show){label(targetLabel,"");return;}
        if(goal<=0){label(targetLabel,html("Log in for the training target"));return;}
        Skill skill=task.trainingSkill;
        int current=snapshot==null?0:snapshot.level(skill);
        Integer remaining=PvpProgress.remainingTrainingXp(snapshot,skill,goal);
        String prefix=actualTask||actualTrainer?"Train to":overview?"Recommended target":"Preview target";
        String value=prefix+": "+skill.getName()+" "+goal
            +(current>0?"<br>Level "+current+" / "+goal:"")
            +(remaining==null?"<br>XP remaining: unknown":remaining==0?"<br>Target reached":"<br>XP remaining: "+String.format("%,d",remaining));
        label(targetLabel,html(value));
    }

    private int displayTrainingGoal(PvpTask task)
    {
        if(task!=null&&training&&PvpAutoProgress.crab(task)&&task.trainingSkill==trainerSkill&&trainerGoal>0)return trainerGoal;
        if(task!=null&&task==lastAutoTask&&lastAutoGoal>0)return lastAutoGoal;
        return PvpProgress.trainingGoal(task,snapshot,config);
    }

    private void refreshDetail()
    {
        PvpTask task=list.getSelectedValue();
        inspectTask.setEnabled(task!=null);
        viewActiveFromDetails.setVisible(lastAutoTask!=null&&task!=lastAutoTask);
        viewActiveFromDetails.setToolTipText(lastAutoTask==null?null:"Current guide: "+lastAutoTask.name);
        updateTrainingTarget(detailTarget,task,false);
        if(task==null){label(detailHeading,"No task selected");label(detailState,"");pinQuest.setEnabled(false);helperStep.setEnabled(false);details.replaceQuietly("");lastDetails="";shopSelected.setEnabled(false);travelButton.setEnabled(false);wikiButton.setEnabled(false);startTrainer.setEnabled(false);return;}
        PvpProgress.Result result=PvpProgress.evaluate(task,snapshot,config);
        label(detailHeading,html(task.name));
        label(detailState,html(result.status+" · "+result.detail));
        detailState.setForeground(result.status==PvpProgress.Status.COMPLETE?GREEN:result.status==PvpProgress.Status.READY?GOLD:MUTED);
        pinQuest.setEnabled(task.quest!=null&&result.status!=PvpProgress.Status.COMPLETE);
        helperStep.setEnabled(task.quest!=null&&result.status==PvpProgress.Status.READY&&!training&&safety.isEmpty());
        PvpTask.Waypoint destination=(PvpTask.Waypoint)locations.getSelectedItem();
        locations.setToolTipText(destination==null?null:destination.label);
        String current=PvpTaskDetails.describe(task,snapshot,config,destination,displayTrainingGoal(task))
            +"\n\nLive safety\n"+detailXpSafety.replace("<br>","\n")+(safety.isEmpty()?"":"\n"+safety);
        // Keep scroll position when the user is reading; do not reset unchanged content every tick.
        if(!Objects.equals(lastDetails,current)) {
            details.replaceQuietly(current);
            lastDetails=current;
        }
        travelButton.setToolTipText("Preview this path without moving or pausing the guide.");
        shopSelected.setEnabled(true);
        travelButton.setEnabled(!training && safety.isEmpty() && result.status==PvpProgress.Status.READY && destination!=null);
        stopButton.setEnabled(busy);
        startTrainer.setToolTipText("Optional combat automation; may move your character. Only available when auto progression is paused.");
        startTrainer.setEnabled(!config.autoAdvance()&&!busy&&!training&&safety.isEmpty()&&PvpSprintPolicy.active(config)
            &&result.status==PvpProgress.Status.READY&&(task.id.equals("gemrange")||task.id.equals("gemstrength")));
        wikiButton.setEnabled(true);
    }
}
