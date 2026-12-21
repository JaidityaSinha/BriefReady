import { useEffect, useId, useMemo, useRef, useState, type KeyboardEvent } from "react";
import { CaretDown } from "@phosphor-icons/react";
import type { ProjectSummary } from "../../types/api";
import { rememberLastOpenedProject } from "../../utils/projectSelection";
import { shortProjectTitle } from "../../utils/projectTitle";
import "./ProjectSelector.css";

interface ProjectSelectorProps {
    className: string;
    label: string;
    options: ProjectSummary[];
    value: string;
    placeholder?: string;
    includePlaceholder?: boolean;
    disabled?: boolean;
    onChange: (value: string) => void;
}

function ProjectSelector({
    className,
    label,
    options,
    value,
    placeholder = "Select a project",
    includePlaceholder = false,
    disabled = false,
    onChange,
}: ProjectSelectorProps) {
    const [open, setOpen] = useState(false);
    const rootRef = useRef<HTMLDivElement>(null);
    const triggerRef = useRef<HTMLButtonElement>(null);
    const optionRefs = useRef<Array<HTMLButtonElement | null>>([]);
    const id = useId();
    const labelId = `${id}-label`;
    const listboxId = `${id}-listbox`;
    const items = useMemo(
        () => includePlaceholder ? [{ id: "", name: placeholder }, ...options] : options,
        [includePlaceholder, options, placeholder],
    );
    const selectedProject = options.find((project) => project.id === value);
    const selectedLabel = selectedProject
        ? shortProjectTitle(selectedProject.name)
        : placeholder;

    useEffect(() => {
        if (value) rememberLastOpenedProject(value);
    }, [value]);

    useEffect(() => {
        if (!open) return;

        const closeOnOutsideClick = (event: MouseEvent) => {
            if (!rootRef.current?.contains(event.target as Node)) {
                setOpen(false);
            }
        };
        document.addEventListener("mousedown", closeOnOutsideClick);
        optionRefs.current[Math.max(0, items.findIndex((project) => project.id === value))]?.focus();

        return () => document.removeEventListener("mousedown", closeOnOutsideClick);
    }, [items, open, value]);

    const focusOption = (index: number) => {
        if (items.length === 0) return;
        const wrappedIndex = (index + items.length) % items.length;
        optionRefs.current[wrappedIndex]?.focus();
    };

    const handleTriggerKeyDown = (event: KeyboardEvent<HTMLButtonElement>) => {
        if (event.key === "ArrowDown" || event.key === "ArrowUp") {
            event.preventDefault();
            setOpen(true);
            const selectedIndex = items.findIndex((project) => project.id === value);
            focusOption(selectedIndex >= 0 ? selectedIndex : 0);
        }
    };

    const handleOptionKeyDown = (
        event: KeyboardEvent<HTMLButtonElement>,
        index: number,
    ) => {
        if (event.key === "ArrowDown") {
            event.preventDefault();
            focusOption(index + 1);
        } else if (event.key === "ArrowUp") {
            event.preventDefault();
            focusOption(index - 1);
        } else if (event.key === "Home") {
            event.preventDefault();
            focusOption(0);
        } else if (event.key === "End") {
            event.preventDefault();
            focusOption(items.length - 1);
        } else if (event.key === "Escape") {
            event.preventDefault();
            setOpen(false);
            triggerRef.current?.focus();
        }
    };

    const selectProject = (projectId: string) => {
        onChange(projectId);
        setOpen(false);
        triggerRef.current?.focus();
    };

    return (
        <div className={`project-selector ${className}`} ref={rootRef}>
            <span className="project-selector__label" id={labelId}>{label}</span>
            <button
                ref={triggerRef}
                className="project-selector__trigger"
                type="button"
                aria-labelledby={`${labelId} ${id}-value`}
                aria-haspopup="listbox"
                aria-expanded={open}
                aria-controls={listboxId}
                disabled={disabled}
                onClick={() => setOpen((current) => !current)}
                onKeyDown={handleTriggerKeyDown}
            >
                <span
                    className="project-selector__value"
                    id={`${id}-value`}
                    title={selectedProject?.name ?? selectedLabel}
                >
                    {selectedLabel}
                </span>
                <CaretDown className="project-selector__chevron" size={16} aria-hidden="true" />
            </button>
            {open && (
                <div
                    className="project-selector__options"
                    id={listboxId}
                    role="listbox"
                    aria-labelledby={labelId}
                >
                    {items.length > 0 ? items.map((project, index) => (
                        <button
                            key={project.id}
                            ref={(element) => { optionRefs.current[index] = element; }}
                            className="project-selector__option"
                            type="button"
                            role="option"
                            aria-selected={project.id === value}
                            onClick={() => selectProject(project.id)}
                            onKeyDown={(event) => handleOptionKeyDown(event, index)}
                            title={project.name}
                        >
                            {shortProjectTitle(project.name)}
                        </button>
                    )) : (
                        <span className="project-selector__empty">{placeholder}</span>
                    )}
                </div>
            )}
        </div>
    );
}

export default ProjectSelector;
