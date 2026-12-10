package placement_assistant;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Maps commonly written skill names to stable comparison names while retaining unknown labels. */
@Component
public class SkillNameNormalizer {
    private final Map<String, String> aliases = new HashMap<>();

    public SkillNameNormalizer() {
        add(".NET", ".NET", "dotnet", ".NET Framework", ".NET Core");
        add("8051", "8051 microcontroller");
        add("AI", "Artificial Intelligence");
        add("Altium Designer", "Altium");
        add("Analog Electronics", "analogue electronics");
        add("Angular", "AngularJS");
        add("ARM", "ARM architecture", "ARM processor");
        add("ARM Cortex", "Cortex-M", "Cortex-A");
        add("ASIC", "ASIC design");
        add("ASP.NET", "ASP dot NET");
        add("AWS", "Amazon Web Services");
        add("Azure", "Microsoft Azure");
        add("C", "C programming", "C language", "Embedded C");
        add("C#", "C Sharp");
        add("C++", "C plus plus", "CPP");
        add("CAN", "CAN bus", "CAN protocol", "Controller Area Network");
        add("CI/CD", "CI-CD", "continuous integration and delivery", "continuous integration + delivery",
                "continuous integration/continuous deployment");
        add("Circuit Design", "electronic circuit design");
        add("CMOS", "CMOS technology");
        add("CSS", "CSS3");
        add("Data Structures and Algorithms", "Data Structures & Algorithms", "DSA");
        add("Deep Learning", "DL");
        add("Digital Electronics", "digital logic design");
        add("Digital Signal Processing", "DSP");
        add("Embedded Systems", "embedded system design");
        add("Express.js", "ExpressJS", "Express JS");
        add("FPGA", "field-programmable gate array", "field programmable gate array");
        add("FreeRTOS", "Free RTOS");
        add("Google Cloud Platform", "Google Cloud", "GCP");
        add("HTML", "HTML5");
        add("I2C", "IIC", "Inter-Integrated Circuit");
        add("Java", "Java SE", "Java EE", "J2EE", "JDK");
        add("JavaScript", "Java Script", "JS");
        add("JUnit", "JUnit 5");
        add("Kubernetes", "K8s");
        add("KiCad", "Ki Cad");
        add("LabVIEW", "Lab View");
        add("Machine Learning", "ML");
        add("MATLAB", "Matlab");
        add("Microcontrollers", "microcontroller", "MCU", "MCUs");
        add("Microprocessors", "microprocessor");
        add("Microsoft SQL Server", "MS SQL Server", "MSSQL");
        add("MongoDB", "Mongo DB");
        add("MySQL", "My SQL");
        add("Natural Language Processing", "NLP");
        add("Networking", "computer networking");
        add("Node.js", "NodeJS", "Node JS");
        add("NumPy", "Numerical Python");
        add("OOP", "object-oriented programming", "object oriented programming");
        add("PCB Design", "printed circuit board design");
        add("PLC", "programmable logic controller", "programmable logic controllers", "PLCs");
        add("PostgreSQL", "Postgres");
        add("Problem Solving", "problem-solving");
        add("Power Electronics");
        add("Proteus", "Proteus Design Suite");
        add("PyTorch", "Pytorch");
        add("Python", "Python 3", "CPython");
        add("Raspberry Pi", "RaspberryPi");
        add("React", "React.js", "ReactJS");
        add("React", "React.js", "ReactJS");
        add("REST APIs", "REST API", "RESTful API", "RESTful APIs", "RESTful services");
        add("RTOS", "real-time operating system", "real time operating system",
                "real-time operating systems", "real time operating systems");
        add("SCADA", "supervisory control and data acquisition");
        add("Scikit-learn", "scikit learn", "sklearn");
        add("Soldering", "surface-mount soldering");
        add("SPI", "Serial Peripheral Interface");
        add("SQL", "Structured Query Language");
        add("SQLite", "SQLite3");
        add("Spring", "Spring Framework");
        add("SystemVerilog", "System Verilog");
        add("TensorFlow", "Tensor Flow");
        add("TypeScript", "TS");
        add("UART", "Universal Asynchronous Receiver Transmitter");
        add("VLSI", "very large scale integration");
        add("Vue.js", "VueJS", "Vue JS");
        add("Xilinx Vivado", "Vivado");
    }

    public String normalize(String skillName) {
        if (skillName == null) {
            return "";
        }
        String cleaned = Normalizer.normalize(skillName, Normalizer.Form.NFKC)
                .replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            return "";
        }
        return aliases.getOrDefault(key(cleaned), cleaned);
    }

    public String comparisonKey(String skillName) {
        return key(normalize(skillName));
    }

    private void add(String canonical, String... variants) {
        aliases.put(key(canonical), canonical);
        for (String variant : variants) {
            aliases.put(key(variant), canonical);
        }
    }

    private String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\s._-]+", "");
    }
}
