package org.workcraft.gui.workspace;

import org.workcraft.Framework;
import org.workcraft.utils.GuiUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The loaded works accepted by the filter, each with a check box, labelled and sorted as in the Workspace panel. The
 * search field hides the unchecked works whose names do not contain the given text.
 */
public class WorkspaceChooser extends JPanel {

    private final List<WorkspaceEntry> works = new ArrayList<>();
    private final Map<WorkspaceEntry, String> labels = new HashMap<>();
    private final Set<WorkspaceEntry> checkedWorks = new HashSet<>();
    private final Map<WorkspaceEntry, String> toolTips = new HashMap<>();
    private final DefaultListModel<WorkspaceEntry> listModel = new DefaultListModel<>();
    private final JList<WorkspaceEntry> list = new JList<>(listModel);
    private final JTextField nameFilter = new JTextField();
    private final JPanel searchPanel = GuiUtils.createLabeledComponent(nameFilter, "Search: ");

    public WorkspaceChooser(Predicate<WorkspaceEntry> filter) {
        super();
        setLayout(GuiUtils.createBorderLayout());
        setBorder(GuiUtils.getEmptyBorder());

        Map<WorkspaceEntry, String> qualifiers = WorkspaceUtils.getLabelQualifiers();
        for (WorkspaceEntry we : Framework.getInstance().getWorkspace().getWorks()) {
            if (filter.test(we)) {
                works.add(we);
                labels.put(we, "<html>" + we.getHtmlTitleMark() + we.getHtmlDetailedLabel(qualifiers.get(we)) + "</html>");
            }
        }
        WorkspaceUtils.sortByLabel(works, qualifiers);

        String tipText = "Hide unchecked works whose names do not contain the given text";
        searchPanel.setToolTipText(tipText);
        nameFilter.setToolTipText(tipText);
        nameFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void removeUpdate(DocumentEvent e) {
                updateList();
            }

            @Override
            public void insertUpdate(DocumentEvent e) {
                updateList();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                updateList();
            }
        });

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new CheckBoxCellRenderer());
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                int index = list.locationToIndex(event.getPoint());
                if (SwingUtilities.isLeftMouseButton(event) && (index >= 0)
                        && list.getCellBounds(index, index).contains(event.getPoint())) {

                    toggle(listModel.get(index));
                }
            }
        });

        list.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if ((event.getKeyCode() == KeyEvent.VK_SPACE) && (list.getSelectedValue() != null)) {
                    toggle(list.getSelectedValue());
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(list);
        JButton toggleButton = new JButton("Toggle selection");
        toggleButton.addActionListener(e -> {
            for (int i = 0; i < listModel.size(); i++) {
                toggle(listModel.get(i));
            }
        });

        add(searchPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(toggleButton, BorderLayout.SOUTH);
        updateList();
    }

    public void setFilterVisibility(boolean value) {
        searchPanel.setVisible(value);
    }

    public void setToolTip(WorkspaceEntry we, String text) {
        if (works.contains(we)) {
            toolTips.put(we, text);
            list.repaint();
        }
    }

    /**
     * Checks or unchecks the work, if the filter accepts it.
     */
    public void setChecked(WorkspaceEntry we, boolean value) {
        if (works.contains(we)) {
            if (value) {
                checkedWorks.add(we);
            } else {
                checkedWorks.remove(we);
            }
            list.repaint();
        }
    }

    /**
     * The checked works, in the order shown.
     */
    public List<WorkspaceEntry> getCheckedWorks() {
        return works.stream().filter(checkedWorks::contains).toList();
    }

    private void toggle(WorkspaceEntry we) {
        setChecked(we, !checkedWorks.contains(we));
    }

    private void updateList() {
        String text = nameFilter.getText().toLowerCase(Locale.ROOT);
        listModel.clear();
        for (WorkspaceEntry we : works) {
            String name = WorkspaceUtils.getLabelName(we).toLowerCase(Locale.ROOT);
            if (checkedWorks.contains(we) || name.contains(text)) {
                listModel.addElement(we);
            }
        }
    }

    private final class CheckBoxCellRenderer extends JCheckBox implements ListCellRenderer<WorkspaceEntry> {

        @Override
        public Component getListCellRendererComponent(JList<? extends WorkspaceEntry> list, WorkspaceEntry we,
                int index, boolean isSelected, boolean cellHasFocus) {

            setText(labels.get(we));
            setSelected(checkedWorks.contains(we));
            setToolTipText(toolTips.get(we));
            setFont(list.getFont());
            setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
            return this;
        }

    }

}
