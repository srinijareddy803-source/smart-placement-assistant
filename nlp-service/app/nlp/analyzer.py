import os
import re
import unicodedata
from collections import Counter
from dataclasses import dataclass

import spacy
from spacy.language import Language
from spacy.matcher import PhraseMatcher

from app.schemas import ResumeAnalysisResponse, ResumeSections, SkillMention


SECTION_HEADINGS: dict[str, tuple[str, ...]] = {
    "education": (
        "education",
        "education background",
        "educational background",
        "academic background",
        "academic details",
        "academic qualifications",
        "education and qualifications",
        "qualifications",
    ),
    "experience": (
        "experience",
        "work experience",
        "professional experience",
        "employment history",
        "work history",
        "career history",
        "industry experience",
        "internship",
        "internships",
        "internship experience",
    ),
    "projects": (
        "project",
        "projects",
        "personal projects",
        "academic projects",
        "selected projects",
        "key projects",
        "project experience",
        "project work",
    ),
    "technical_skills": (
        "skills",
        "technical skills",
        "core skills",
        "skills and technologies",
        "skills and tools",
        "technical skills and tools",
        "tools and technologies",
        "technical competencies",
        "core competencies",
        "skills summary",
    ),
    "certifications": (
        "certification",
        "certifications",
        "certificate",
        "certificates",
        "professional certifications",
        "licenses and certifications",
        "licences and certifications",
    ),
}


@dataclass(frozen=True)
class SkillDefinition:
    canonical_name: str
    category: str
    aliases: tuple[str, ...]
    # Short aliases such as C, TS, or ML only count within a skills section.
    contextual_aliases: tuple[str, ...] = ()


# This is an explicit dictionary-backed NLP vocabulary, not a trained model.
# Aliases normalize to one canonical result name.
SKILL_DEFINITIONS: tuple[SkillDefinition, ...] = (
    SkillDefinition(".NET", "technical", (".NET", "dotnet", ".NET Framework", ".NET Core")),
    SkillDefinition("8051", "technical", ("8051", "8051 microcontroller")),
    SkillDefinition("AI", "technical", ("artificial intelligence",), ("AI",)),
    SkillDefinition("Altium Designer", "technical", ("Altium Designer", "Altium")),
    SkillDefinition("Analog Electronics", "technical", ("analog electronics", "analogue electronics")),
    SkillDefinition("Angular", "technical", ("Angular", "AngularJS")),
    SkillDefinition("Arduino", "technical", ("Arduino",)),
    SkillDefinition("ARM", "technical", ("ARM architecture", "ARM processor"), ("ARM",)),
    SkillDefinition("ARM Cortex", "technical", ("ARM Cortex", "Cortex-M", "Cortex-A")),
    SkillDefinition("ASIC", "technical", ("ASIC", "ASIC design")),
    SkillDefinition("ASP.NET", "technical", ("ASP.NET", "ASP dot NET")),
    SkillDefinition("AWS", "technical", ("AWS", "Amazon Web Services")),
    SkillDefinition("Azure", "technical", ("Microsoft Azure", "Azure")),
    SkillDefinition("C", "technical", ("C programming", "C language", "embedded C"), ("C",)),
    SkillDefinition("C#", "technical", ("C#", "C Sharp")),
    SkillDefinition("C++", "technical", ("C++", "C plus plus", "CPP")),
    SkillDefinition("CAN", "technical", ("CAN bus", "CAN protocol", "Controller Area Network")),
    SkillDefinition("Cadence Virtuoso", "technical", ("Cadence Virtuoso", "Virtuoso")),
    SkillDefinition("CI/CD", "technical", ("CI/CD", "continuous integration and delivery", "continuous integration/continuous deployment")),
    SkillDefinition("Circuit Design", "technical", ("circuit design", "electronic circuit design")),
    SkillDefinition("CMOS", "technical", ("CMOS", "CMOS technology")),
    SkillDefinition("CSS", "technical", ("CSS", "CSS3")),
    SkillDefinition("Data Structures and Algorithms", "technical", ("data structures and algorithms", "DSA")),
    SkillDefinition("Deep Learning", "technical", ("deep learning",), ("DL",)),
    SkillDefinition("Digital Electronics", "technical", ("digital electronics", "digital logic design")),
    SkillDefinition("Digital Signal Processing", "technical", ("digital signal processing", "DSP")),
    SkillDefinition("Django", "technical", ("Django",)),
    SkillDefinition("Docker", "technical", ("Docker",)),
    SkillDefinition("Embedded Systems", "technical", ("embedded systems", "embedded system design")),
    SkillDefinition("Express.js", "technical", ("Express.js", "ExpressJS", "Express")),
    SkillDefinition("FastAPI", "technical", ("FastAPI",)),
    SkillDefinition("Flask", "technical", ("Flask",)),
    SkillDefinition("FPGA", "technical", ("FPGA", "field-programmable gate array")),
    SkillDefinition("FreeRTOS", "technical", ("FreeRTOS", "Free RTOS")),
    SkillDefinition("Git", "technical", ("Git",)),
    SkillDefinition("GitHub", "technical", ("GitHub", "Git Hub")),
    SkillDefinition("Google Cloud Platform", "technical", ("Google Cloud Platform", "Google Cloud"), ("GCP",)),
    SkillDefinition("GraphQL", "technical", ("GraphQL",)),
    SkillDefinition("HTML", "technical", ("HTML", "HTML5")),
    SkillDefinition("I2C", "technical", ("I2C", "IIC", "Inter-Integrated Circuit")),
    SkillDefinition("Java", "technical", ("Java", "Java SE", "Java EE", "J2EE", "JDK")),
    SkillDefinition("JavaScript", "technical", ("JavaScript", "Java Script"), ("JS",)),
    SkillDefinition("Jenkins", "technical", ("Jenkins",)),
    SkillDefinition("Jest", "technical", ("Jest",)),
    SkillDefinition("JUnit", "technical", ("JUnit", "JUnit 5")),
    SkillDefinition("Kubernetes", "technical", ("Kubernetes", "K8s")),
    SkillDefinition("KiCad", "technical", ("KiCad", "Ki Cad")),
    SkillDefinition("LabVIEW", "technical", ("LabVIEW", "Lab View")),
    SkillDefinition("Linux", "technical", ("Linux",)),
    SkillDefinition("MATLAB", "technical", ("MATLAB",)),
    SkillDefinition("Machine Learning", "technical", ("machine learning",), ("ML",)),
    SkillDefinition("Maven", "technical", ("Apache Maven", "Maven")),
    SkillDefinition("Microcontrollers", "technical", ("microcontroller", "microcontrollers"), ("MCU", "MCUs")),
    SkillDefinition("Microprocessors", "technical", ("microprocessor", "microprocessors")),
    SkillDefinition("Microservices", "technical", ("microservice", "microservices")),
    SkillDefinition("Microsoft SQL Server", "technical", ("Microsoft SQL Server", "MS SQL Server", "MSSQL")),
    SkillDefinition("Modbus", "technical", ("Modbus",)),
    SkillDefinition("MongoDB", "technical", ("MongoDB", "Mongo DB")),
    SkillDefinition("Multisim", "technical", ("Multisim",)),
    SkillDefinition("MySQL", "technical", ("MySQL", "My SQL")),
    SkillDefinition("Natural Language Processing", "technical", ("natural language processing",), ("NLP",)),
    SkillDefinition("Networking", "technical", ("computer networking", "networking")),
    SkillDefinition("Node.js", "technical", ("Node.js", "NodeJS", "Node JS")),
    SkillDefinition("NumPy", "technical", ("NumPy", "Numerical Python")),
    SkillDefinition("Oracle Database", "technical", ("Oracle Database", "Oracle SQL")),
    SkillDefinition("OOP", "technical", ("object-oriented programming", "object oriented programming"), ("OOP",)),
    SkillDefinition("PCB Design", "technical", ("PCB design", "printed circuit board design")),
    SkillDefinition("PLC", "technical", ("programmable logic controller", "programmable logic controllers"), ("PLC", "PLCs")),
    SkillDefinition("PostgreSQL", "technical", ("PostgreSQL", "Postgres")),
    SkillDefinition("Power Electronics", "technical", ("power electronics",)),
    SkillDefinition("Problem Solving", "soft", ("problem solving", "problem-solving")),
    SkillDefinition("Proteus", "technical", ("Proteus Design Suite", "Proteus")),
    SkillDefinition("PyTorch", "technical", ("PyTorch", "Pytorch")),
    SkillDefinition("Python", "technical", ("Python", "Python 3", "CPython")),
    SkillDefinition("Raspberry Pi", "technical", ("Raspberry Pi", "RaspberryPi")),
    SkillDefinition("React", "technical", ("React", "React.js", "ReactJS")),
    SkillDefinition("Redis", "technical", ("Redis",)),
    SkillDefinition("REST APIs", "technical", ("REST API", "REST APIs", "RESTful API", "RESTful services")),
    SkillDefinition("RTOS", "technical", ("RTOS", "real-time operating system", "real time operating system", "real-time operating systems", "real time operating systems")),
    SkillDefinition("Ruby", "technical", ("Ruby",)),
    SkillDefinition("SCADA", "technical", ("SCADA", "supervisory control and data acquisition")),
    SkillDefinition("Scikit-learn", "technical", ("scikit-learn", "scikit learn", "sklearn")),
    SkillDefinition("Signal Processing", "technical", ("signal processing",)),
    SkillDefinition("Simulink", "technical", ("Simulink",)),
    SkillDefinition("Soldering", "technical", ("soldering", "surface-mount soldering")),
    SkillDefinition("SPI", "technical", ("SPI", "Serial Peripheral Interface")),
    SkillDefinition("Spring", "technical", ("Spring Framework",)),
    SkillDefinition("Spring Boot", "technical", ("Spring Boot",)),
    SkillDefinition("SQLite", "technical", ("SQLite", "SQLite3")),
    SkillDefinition("SQL", "technical", ("SQL", "Structured Query Language")),
    SkillDefinition("STM32", "technical", ("STM32",)),
    SkillDefinition("SystemVerilog", "technical", ("SystemVerilog", "System Verilog")),
    SkillDefinition("TensorFlow", "technical", ("TensorFlow", "Tensor Flow")),
    SkillDefinition("TypeScript", "technical", ("TypeScript",), ("TS",)),
    SkillDefinition("UART", "technical", ("UART", "Universal Asynchronous Receiver Transmitter")),
    SkillDefinition("VHDL", "technical", ("VHDL",)),
    SkillDefinition("Verilog", "technical", ("Verilog",)),
    SkillDefinition("VLSI", "technical", ("VLSI", "very large scale integration")),
    SkillDefinition("Vue.js", "technical", ("Vue.js", "VueJS", "Vue JS")),
    SkillDefinition("Web Development", "technical", ("web development",)),
    SkillDefinition("Xilinx Vivado", "technical", ("Xilinx Vivado", "Vivado")),
    SkillDefinition("Communication Skills", "soft", ("communication skills", "verbal communication")),
)


_CONTROL_CHARS = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_WRAPPED_HYPHEN = re.compile(r"(?<=\w)-[ \t]*\n[ \t]*(?=\w)")
_SPACE_RUN = re.compile(r"[ \t]+")
_HEADING_PREFIX = re.compile(r"^\s*(?:#{1,6}\s*)?(?:(?:\d+(?:\.\d+)*[.)]?|[•▪●◦*‣])\s*)*")
_HEADING_SUFFIX = re.compile(r"[\W\s|]+$")


def _normalize_text(text: str) -> str:
    # Replace malformed lone surrogates, normalize compatibility characters, and
    # preserve line breaks because section detection depends on them.
    safe_text = text.encode("utf-8", "replace").decode("utf-8")
    safe_text = unicodedata.normalize("NFKC", safe_text)
    safe_text = safe_text.replace("\r\n", "\n").replace("\r", "\n").replace("\u2028", "\n").replace("\u2029", "\n")
    safe_text = safe_text.replace("\u00a0", " ").replace("\t", " ")
    safe_text = _WRAPPED_HYPHEN.sub("", safe_text)
    safe_text = _CONTROL_CHARS.sub(" ", safe_text)
    return "\n".join(_SPACE_RUN.sub(" ", line).strip() for line in safe_text.split("\n"))


def _heading_key(line: str) -> str:
    cleaned = line.strip().strip("*_~` ")
    cleaned = _HEADING_PREFIX.sub("", cleaned).strip("*_~` ")
    cleaned = _HEADING_SUFFIX.sub("", cleaned.strip())
    cleaned = cleaned.replace("&", " and ").replace("/", " and ")
    return _SPACE_RUN.sub(" ", cleaned.casefold()).strip()


def _alias_key(value: str) -> str:
    normalized = unicodedata.normalize("NFKC", value).casefold().strip()
    normalized = normalized.replace("&", " and ")
    # Preserve + and # so C, C++, and C# remain different canonical skills.
    return re.sub(r"[\s._-]+", "", normalized)


class ResumeAnalyzer:
    """Lightweight spaCy phrase matching with explicit heading and alias rules."""

    def __init__(self, model_name: str | None = None, nlp: Language | None = None) -> None:
        requested_model = model_name or os.getenv("SPACY_MODEL", "en_core_web_sm")
        if nlp is not None:
            self.nlp = nlp
            self.model_name = requested_model
        else:
            try:
                self.nlp = spacy.load(requested_model, disable=["parser", "tagger", "lemmatizer", "ner"])
                self.model_name = requested_model
            except OSError:
                self.nlp = spacy.blank("en")
                self.model_name = "blank_en (statistical model not installed)"

        self.matcher = PhraseMatcher(self.nlp.vocab, attr="LOWER")
        self._labels: dict[str, tuple[str, str, bool, str]] = {}
        self._alias_to_canonical: dict[str, str] = {}
        self._heading_to_section: dict[str, str] = {}
        for section_name, aliases in SECTION_HEADINGS.items():
            for alias in aliases:
                self._heading_to_section[_heading_key(alias)] = section_name

        for skill_index, definition in enumerate(SKILL_DEFINITIONS):
            contextual = {_alias_key(alias) for alias in definition.contextual_aliases}
            aliases = tuple(dict.fromkeys((*definition.aliases, *definition.contextual_aliases)))
            for alias_index, alias in enumerate(aliases):
                alias_key = _alias_key(alias)
                prior = self._alias_to_canonical.get(alias_key)
                if prior is not None and prior != definition.canonical_name:
                    raise ValueError(f"Skill alias maps to more than one canonical name: {alias}")
                self._alias_to_canonical[alias_key] = definition.canonical_name

                pattern_id = f"SKILL_{skill_index}_{alias_index}"
                self.matcher.add(pattern_id, [self.nlp.make_doc(alias)])
                self._labels[pattern_id] = (
                    definition.canonical_name,
                    definition.category,
                    alias_key in contextual,
                    alias,
                )

    def normalize_skill_name(self, raw_skill: str) -> str | None:
        """Return the stable display name for a known alias; unknown terms stay unknown."""
        return self._alias_to_canonical.get(_alias_key(raw_skill))

    def analyze(self, resume_text: str) -> ResumeAnalysisResponse:
        normalized_text = _normalize_text(resume_text if isinstance(resume_text, str) else "")
        if not normalized_text.strip():
            return self._empty_response()

        section_flags, section_spans = self._find_sections(normalized_text)
        doc = self.nlp(normalized_text)
        raw_matches: list[tuple[int, int, str, str, bool, str]] = []
        for match_id, start, end in self.matcher(doc):
            label = self._labels[self.nlp.vocab.strings[match_id]]
            start_char = doc[start].idx
            end_char = doc[end - 1].idx + len(doc[end - 1])
            raw_matches.append((start_char, end_char, *label))

        # Prefer longer phrases when matches overlap (for example Spring Boot/Spring).
        accepted: list[tuple[int, int, str, str, bool, str]] = []
        counts: Counter[tuple[str, str]] = Counter()
        for match in sorted(raw_matches, key=lambda item: (item[0], -(item[1] - item[0]), item[2])):
            start_char, end_char, canonical_name, category, contextual, alias = match
            if self._is_ambiguous_single_letter(canonical_name, alias, normalized_text, start_char, end_char):
                continue
            if contextual and not self._inside_skills_section(start_char, section_spans):
                continue
            if any(start_char < prior_end and end_char > prior_start for prior_start, prior_end, *_ in accepted):
                continue
            accepted.append(match)
            normalized_name = self.normalize_skill_name(canonical_name) or canonical_name
            counts[(normalized_name, category)] += 1

        skills = [
            SkillMention(
                name=name,
                category=category,  # type: ignore[arg-type]
                occurrence_count=count,
                match_method="spacy_phrase_matcher",
            )
            for (name, category), count in sorted(counts.items(), key=lambda item: item[0][0].casefold())
        ]

        return ResumeAnalysisResponse(
            analysis_method="spaCy PhraseMatcher skill lexicon + normalized section-heading rules",
            spacy_model=self.model_name,
            identified_skills=skills,
            sections=ResumeSections(**section_flags),
        )

    @staticmethod
    def _is_ambiguous_single_letter(
        canonical_name: str, alias: str, text: str, start: int, end: int
    ) -> bool:
        if canonical_name != "C" or _alias_key(alias) != "c":
            return False
        # The contextual C alias is enabled in a Skills section. Do not read the C
        # token inside C++, C#, or an ordinary word as the standalone language.
        before = text[start - 1] if start else " "
        after = text[end] if end < len(text) else " "
        return before.isalnum() or before == "_" or after.isalnum() or after in {"_", "+", "#"}

    @staticmethod
    def _inside_skills_section(start: int, section_spans: list[tuple[int, int, str]]) -> bool:
        return any(section == "technical_skills" and left <= start < right for left, right, section in section_spans)

    def _find_sections(self, text: str) -> tuple[dict[str, bool], list[tuple[int, int, str]]]:
        found = {name: False for name in SECTION_HEADINGS}
        spans: list[tuple[int, int, str]] = []
        current_section: str | None = None
        current_start = 0
        offset = 0

        for line in text.splitlines(keepends=True):
            section = self._heading_to_section.get(_heading_key(line))
            line_end = offset + len(line)
            if section:
                found[section] = True
                if current_section is not None and current_start < offset:
                    spans.append((current_start, offset, current_section))
                current_section = section
                current_start = line_end
            offset = line_end

        if current_section is not None and current_start < len(text):
            spans.append((current_start, len(text), current_section))
        return found, spans

    def _empty_response(self) -> ResumeAnalysisResponse:
        return ResumeAnalysisResponse(
            analysis_method="spaCy PhraseMatcher skill lexicon + normalized section-heading rules",
            spacy_model=self.model_name,
            identified_skills=[],
            sections=ResumeSections(),
        )
