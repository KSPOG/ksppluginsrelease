package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/** Fixed, compact status view; no changing tabs, forced scroll or game actions. */
final class PvpXpGuardPanel extends PluginPanel
{
    private static final Color GREEN=new Color(107,201,140),AMBER=new Color(247,188,100),RED=new Color(242,115,115);
    private final KspPvpAccountBuilderPlugin plugin;
    private final JLabel status=new JLabel("Waiting for login"),stance=new JLabel("—"),retaliate=new JLabel("—"),blocked=new JLabel("0");
    private final JTextArea risk=message(),incident=message(),lastBlock=message(),notice=message();
    private final Map<Skill,JLabel> values=new EnumMap<>(Skill.class);
    private final JButton acknowledge=new JButton("Acknowledge XP changes");
    private final JButton openTracker=new JButton("Open progress tracker"),stopTracker=new JButton("Stop local tracker");
    private final JTextArea trackerState=message();
    private final AtomicReference<KspPvpAccountBuilderPlugin.View> latest=new AtomicReference<>();
    private final AtomicBoolean scheduled=new AtomicBoolean();
    private KspPvpAccountBuilderPlugin.View shown=KspPvpAccountBuilderPlugin.View.waiting();

    PvpXpGuardPanel(KspPvpAccountBuilderPlugin plugin){
        super();this.plugin=plugin;
        JPanel content=new JPanel();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBorder(new EmptyBorder(10,8,12,8));
        content.setBackground(ColorScheme.DARK_GRAY_COLOR);
        setLayout(new BorderLayout());add(content,BorderLayout.NORTH);
        JLabel title=new JLabel("PvP XP Guard");title.setFont(title.getFont().deriveFont(Font.BOLD,15f));addRow(content,title);
        JLabel version=new JLabel("v"+KspPvpAccountBuilderPlugin.VERSION+"  ·  F2P & Members");version.setForeground(Color.LIGHT_GRAY);addRow(content,version);
        spacer(content);status.setFont(status.getFont().deriveFont(Font.BOLD));addRow(content,status);
        addRow(content,risk);
        section(content,"Progress tracker");
        addRow(content,openTracker);addRow(content,stopTracker);addRow(content,trackerState);
        openTracker.addActionListener(e->plugin.openTracker());stopTracker.addActionListener(e->plugin.stopTracker());
        trackerStatus("Optional read-only local tracker. Start when needed.",false);
        section(content,"Combat safety");row(content,"Attack style",stance);row(content,"Auto-retaliate",retaliate);
        section(content,"Protected experience");
        for(Skill skill:PvpXpBaseline.PROTECTED){JLabel value=new JLabel("—");values.put(skill,value);row(content,skill.getName(),value);}
        addRow(content,incident);acknowledge.setVisible(false);addRow(content,acknowledge);addRow(content,notice);
        acknowledge.addActionListener(e->{
            PvpXpBaseline.Acknowledgement expected=shown.acknowledgement;
            if(expected==null)return;
            int confirm=JOptionPane.showConfirmDialog(this,"Acknowledge the following already-earned XP?\n\n"+expected.description()
                +"\nXP cannot be undone. The guard will stay active.","Acknowledge protected XP",JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE);
            if(confirm==JOptionPane.OK_OPTION)plugin.acknowledge(expected);
        });
        section(content,"Prevented actions");row(content,"Blocked clicks",blocked);addRow(content,lastBlock);
        section(content,"XP policy");JTextArea rules=message();rules.setText("Allowed: Strength, Ranged, Magic and incidental combat Hitpoints.\n\nAttack, Defence and Prayer are protected. Selectable XP rewards: Strength, Ranged or Magic only.\n\nOrdinary non-combat training is not blocked.");addRow(content,rules);
        spacer(content);JTextArea caveat=message();caveat.setForeground(AMBER);caveat.setText("Client-side guard only. Quest completion, ongoing hits and actions that bypass menu events can still grant XP. Always review quest rewards.");addRow(content,caveat);
        update(shown);
    }

    void trackerStatus(String status,boolean active){
        text(trackerState,status);stopTracker.setEnabled(active);
    }

    private static JTextArea message(){
        JTextArea area=new JTextArea();area.setEditable(false);area.setFocusable(false);area.setLineWrap(true);area.setWrapStyleWord(true);
        area.setOpaque(false);area.setFont(UIManager.getFont("Label.font"));area.setForeground(Color.LIGHT_GRAY);area.setBorder(new EmptyBorder(3,0,3,0));
        area.setColumns(19);
        if(area.getCaret() instanceof javax.swing.text.DefaultCaret)((javax.swing.text.DefaultCaret)area.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        return area;
    }
    private static void addRow(JPanel content,JComponent component){
        component.setAlignmentX(LEFT_ALIGNMENT);
        if(!(component instanceof JTextArea))component.setMaximumSize(new Dimension(Integer.MAX_VALUE,component.getPreferredSize().height));
        content.add(component);
    }
    private static void spacer(JPanel content){content.add(Box.createVerticalStrut(8));}
    private static void section(JPanel content,String text){
        spacer(content);JSeparator separator=new JSeparator();addRow(content,separator);spacer(content);
        JLabel title=new JLabel(text);title.setFont(title.getFont().deriveFont(Font.BOLD));title.setForeground(Color.LIGHT_GRAY);addRow(content,title);
    }
    private static void row(JPanel content,String left,JLabel right){
        JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(false);row.setBorder(new EmptyBorder(3,0,3,0));
        row.add(new JLabel(left),BorderLayout.WEST);right.setHorizontalAlignment(SwingConstants.RIGHT);row.add(right,BorderLayout.CENTER);addRow(content,row);
    }

    void enqueue(KspPvpAccountBuilderPlugin.View view){
        latest.set(view);
        if(scheduled.compareAndSet(false,true))SwingUtilities.invokeLater(this::drain);
    }
    private void drain(){
        KspPvpAccountBuilderPlugin.View next=latest.getAndSet(null);if(next!=null)update(next);
        scheduled.set(false);if(latest.get()!=null&&scheduled.compareAndSet(false,true))SwingUtilities.invokeLater(this::drain);
    }
    private static void text(JLabel label,String value){if(!value.equals(label.getText()))label.setText(value);}
    private static void text(JTextArea area,String value){if(!value.equals(area.getText()))area.setText(value);}

    void update(KspPvpAccountBuilderPlugin.View view){
        shown=view;
        boolean safe=view.loggedIn&&view.verified&&view.risk.isEmpty();
        text(status,!view.loggedIn?"Waiting for login":safe?"Protection active":"Protection active · check style");
        status.setForeground(!view.loggedIn?Color.LIGHT_GRAY:safe?GREEN:AMBER);
        text(risk,view.loggedIn&&view.risk.isEmpty()?"Unsafe menu actions are blocked.":view.risk);risk.setForeground(safe?GREEN:AMBER);
        text(stance,view.style);stance.setForeground(safe?GREEN:AMBER);
        text(retaliate,view.verified?(view.retaliation?"ON":"OFF"):"—");
        for(Skill skill:PvpXpBaseline.PROTECTED){
            Integer actual=view.xp.get(skill),base=view.baseline.get(skill);JLabel label=values.get(skill);
            text(label,actual==null?"—":base==null?actual+" XP":actual+" XP"+(actual>base?" (+"+(actual-base)+")":""));
            label.setForeground(actual!=null&&base!=null&&actual>base?RED:Color.LIGHT_GRAY);
        }
        String changes=view.loggedIn&&view.verified?PvpXpBaseline.changes(view.baseline,view.xp):"";
        text(incident,changes.isEmpty()?(view.verified?"No changes from saved baseline.":""):changes);incident.setForeground(changes.isEmpty()?GREEN:RED);
        if(acknowledge.isVisible()!=(view.acknowledgement!=null))acknowledge.setVisible(view.acknowledgement!=null);
        text(notice,view.notice);text(blocked,Long.toString(view.blockedClicks));
        text(lastBlock,view.lastBlocked.isEmpty()?"No blocked clicks this session.":view.lastBlocked);
    }
}
