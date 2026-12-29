import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class StudentAttendance extends JFrame {
    private final Path file = Paths.get("attendance.txt");
    // student name -> (date -> status)
    private final Map<String, Map<String, String>> students = new LinkedHashMap<>();
    private String date = LocalDate.now().toString();
    private boolean canSave = true;
    private boolean refreshing = false;

    private final JTextField dateField = new JTextField(date, 10);
    private final JTextField nameField = new JTextField(18);
    private final JLabel summary = new JLabel();
    private final DefaultTableModel model =
            new DefaultTableModel(new String[]{"Student", "Status", "Attendance"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return column == 1;
        }
    };
    private final JTable table = new JTable(model);

    public StudentAttendance() {
        super("Student Attendance System");
        load();

        JButton showButton = new JButton("Show date");
        JButton addButton = new JButton("Add student");
        JButton allButton = new JButton("Mark all present");
        JButton removeButton = new JButton("Remove selected");

        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("Date (YYYY-MM-DD):"));
        row1.add(dateField);
        row1.add(showButton);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(new JLabel("Name:"));
        row2.add(nameField);
        row2.add(addButton);
        top.add(row1);
        top.add(row2);

        JPanel bottom = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel();
        buttons.add(allButton);
        buttons.add(removeButton);
        bottom.add(summary, BorderLayout.WEST);
        bottom.add(buttons, BorderLayout.EAST);

        table.setRowHeight(26);
        table.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(
                new JComboBox<>(new String[]{"", "Present", "Late", "Absent"})));

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        showButton.addActionListener(e -> changeDate());
        dateField.addActionListener(e -> changeDate());
        addButton.addActionListener(e -> addStudent());
        nameField.addActionListener(e -> addStudent());
        allButton.addActionListener(e -> markAll());
        removeButton.addActionListener(e -> removeStudent());

        model.addTableModelListener(e -> {
            if (refreshing || e.getColumn() != 1) {
                return;
            }
            int row = e.getFirstRow();
            String name = (String) model.getValueAt(row, 0);
            String status = (String) model.getValueAt(row, 1);
            if (status.isEmpty()) {
                students.get(name).remove(date);
            } else {
                students.get(name).put(date, status);
            }
            save();
            SwingUtilities.invokeLater(this::refresh);
        });

        setSize(620, 450);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        refresh();
    }

    private void stopEditing() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
    }

    private void changeDate() {
        stopEditing();
        try {
            date = LocalDate.parse(dateField.getText().trim()).toString();
            dateField.setText(date);
            refresh();
        } catch (DateTimeParseException ex) {
            JOptionPane.showMessageDialog(this, "Type the date like 2026-12-29.");
        }
    }

    private void addStudent() {
        stopEditing();
        String name = nameField.getText().replace('\t', ' ').trim();
        if (name.isEmpty()) {
            return;
        }
        if (students.containsKey(name)) {
            JOptionPane.showMessageDialog(this, "That student is already on the list.");
            return;
        }
        students.put(name, new TreeMap<>());
        nameField.setText("");
        save();
        refresh();
    }

    private void markAll() {
        stopEditing();
        for (Map<String, String> records : students.values()) {
            records.put(date, "Present");
        }
        save();
        refresh();
    }

    private void removeStudent() {
        stopEditing();
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select a student first.");
            return;
        }
        String name = (String) model.getValueAt(row, 0);
        int answer = JOptionPane.showConfirmDialog(this,
                "Remove " + name + " and all their records?",
                "Remove student", JOptionPane.YES_NO_OPTION);
        if (answer == JOptionPane.YES_OPTION) {
            students.remove(name);
            save();
            refresh();
        }
    }

    private void refresh() {
        refreshing = true;
        model.setRowCount(0);
        int present = 0, late = 0, absent = 0;
        for (Map.Entry<String, Map<String, String>> s : students.entrySet()) {
            Map<String, String> records = s.getValue();
            String status = records.getOrDefault(date, "");
            if (status.equals("Present")) present++;
            if (status.equals("Late")) late++;
            if (status.equals("Absent")) absent++;

            String rate = "No record";
            if (!records.isEmpty()) {
                long attended = records.values().stream()
                        .filter(v -> !v.equals("Absent")).count();
                rate = Math.round(attended * 100.0 / records.size()) + "%";
            }
            model.addRow(new Object[]{s.getKey(), status, rate});
        }
        summary.setText("  " + date + "   Present: " + present
                + "   Late: " + late + "   Absent: " + absent);
        refreshing = false;
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t");
                Map<String, String> records = new TreeMap<>();
                for (int i = 1; i < parts.length; i++) {
                    String[] pair = parts[i].split("=", 2);
                    if (pair.length == 2) {
                        records.put(pair[0], pair[1]);
                    }
                }
                if (!parts[0].isEmpty()) {
                    students.put(parts[0], records);
                }
            }
        } catch (IOException ex) {
            canSave = false;
            JOptionPane.showMessageDialog(null,
                    "Could not read attendance.txt. Changes will not be saved.");
        }
    }

    private void save() {
        if (!canSave) {
            return;
        }
        java.util.List<String> lines = new ArrayList<>();
        students.forEach((name, records) -> {
            StringBuilder line = new StringBuilder(name);
            records.forEach((d, status) -> line.append('\t').append(d).append('=').append(status));
            lines.add(line.toString());
        });
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not save: " + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new StudentAttendance().setVisible(true));
    }
}