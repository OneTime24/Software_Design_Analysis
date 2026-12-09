from html import escape
from pathlib import Path
import re
import sys
import tempfile

try:
    from weasyprint import HTML
except ImportError:
    sys.exit("Install WeasyPrint 70 or newer to regenerate the project PDFs.")


SVG_STYLES = {
    "lane": {"fill": "#f5f8f6", "stroke": "#cbd9ce", "stroke-width": "2"},
    "lane-title": {
        "fill": "#1d5038",
        "font-size": "22px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "font-weight": "700",
        "text-anchor": "middle",
    },
    "box": {"fill": "#ffffff", "stroke": "#4a8061", "stroke-width": "2.5", "rx": "14"},
    "box-blue": {"fill": "#edf4f8", "stroke": "#4f7892", "stroke-width": "2.5", "rx": "14"},
    "box-gold": {"fill": "#fbf5e8", "stroke": "#bc9344", "stroke-width": "2.5", "rx": "14"},
    "box-red": {"fill": "#fbefed", "stroke": "#bd7268", "stroke-width": "2.5", "rx": "14"},
    "decision": {"fill": "#fff8e9", "stroke": "#bf9343", "stroke-width": "2.5"},
    "node-title": {
        "fill": "#1e3e2e",
        "font-size": "18px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "font-weight": "700",
        "text-anchor": "middle",
    },
    "node-text": {
        "fill": "#42584b",
        "font-size": "15px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "text-anchor": "middle",
    },
    "small-text": {
        "fill": "#5d7065",
        "font-size": "13px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "text-anchor": "middle",
    },
    "arrow": {"fill": "none", "stroke": "#477958", "stroke-width": "3", "marker-end": "url(#arrow)"},
    "arrow-blue": {"fill": "none", "stroke": "#557d97", "stroke-width": "3", "marker-end": "url(#arrowBlue)"},
    "arrow-dash": {
        "fill": "none",
        "stroke": "#ad8234",
        "stroke-width": "2.5",
        "stroke-dasharray": "8 6",
        "marker-end": "url(#arrowGold)",
    },
    "link-label": {
        "fill": "#765d2d",
        "font-size": "13px",
        "font-family": "Liberation Sans, Arial, sans-serif",
    },
    "footnote": {
        "fill": "#5c6e63",
        "font-size": "13px",
        "font-family": "Liberation Sans, Arial, sans-serif",
    },
    "uml": {"fill": "#ffffff", "stroke": "#4c8062", "stroke-width": "2"},
    "uml-head": {"fill": "#e8f1eb", "stroke": "#4c8062", "stroke-width": "2"},
    "uml-name": {
        "fill": "#1c4933",
        "font-size": "17px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "font-weight": "700",
        "text-anchor": "middle",
    },
    "uml-text": {
        "fill": "#42584b",
        "font-size": "13px",
        "font-family": "Liberation Sans, Arial, sans-serif",
    },
    "rel": {"fill": "#f2f6f3", "stroke": "#7d9986", "stroke-width": "1.8", "rx": "9"},
    "rel-title": {
        "fill": "#224b35",
        "font-size": "16px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "font-weight": "700",
        "text-anchor": "middle",
    },
    "rel-text": {
        "fill": "#465e50",
        "font-size": "12.5px",
        "font-family": "Liberation Sans, Arial, sans-serif",
        "text-anchor": "middle",
    },
    "assoc": {"fill": "none", "stroke": "#87988d", "stroke-width": "2", "marker-end": "url(#arrGray3)"},
}


def inline_svg_attributes(source: str) -> str:
    tag_pattern = re.compile(r'<([A-Za-z][\w:-]*)\b([^>]*?)\sclass="([^"]+)"([^>]*)>', re.DOTALL)

    def replace_tag(match: re.Match[str]) -> str:
        tag, before, class_names, after = match.groups()
        attributes = before + after
        self_closing = attributes.rstrip().endswith("/")
        if self_closing:
            attributes = attributes.rstrip()[:-1].rstrip()
        for class_name in class_names.split():
            for name, value in SVG_STYLES.get(class_name, {}).items():
                if not re.search(rf'\b{re.escape(name)}=', attributes):
                    attributes += f' {name}="{escape(value, quote=True)}"'
        return f"<{tag}{attributes}{'/' if self_closing else ''}>"

    return tag_pattern.sub(replace_tag, source)


def render(source: Path, output: Path, inline_svg: bool = False) -> None:
    markup = source.read_text(encoding="utf-8")
    if inline_svg:
        markup = re.sub(
            r"(<svg\b.*?</svg>)",
            lambda match: inline_svg_attributes(match.group(1)),
            markup,
            flags=re.DOTALL,
        )
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", suffix=".html") as temporary:
            temporary.write(markup)
            temporary.flush()
            HTML(filename=temporary.name).write_pdf(output)
    else:
        HTML(filename=str(source)).write_pdf(output)


def main() -> None:
    docs = Path(__file__).resolve().parent
    render(docs / "DriveEasy_Project_Overview.html", docs / "DriveEasy_Project_Overview.pdf")
    render(
        docs / "DriveEasy_Architecture_Diagrams.html",
        docs / "DriveEasy_Architecture_Diagrams.pdf",
        inline_svg=True,
    )


if __name__ == "__main__":
    main()
