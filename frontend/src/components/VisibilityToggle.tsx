import clsx from "clsx";
import { Globe, Lock } from "lucide-react";

type Props = {
    isPublic: boolean,
    onChange: (isPublic: boolean) => void,
    disabled?: boolean,
    className?: string,
};

const options = [
    { value: false, label: "Private", Icon: Lock },
    { value: true, label: "Public", Icon: Globe },
] as const;

const VisibilityToggle = ({ isPublic, onChange, disabled, className }: Props) => (
    <div role="radiogroup" aria-label="Visibility" className={clsx("inline-flex rounded-md border border-hairline bg-fields p-0.5", className)}>
        {options.map(({ value, label, Icon }) => {
            const selected = value === isPublic;
            return (
                <button
                    key={label}
                    type="button"
                    role="radio"
                    aria-checked={selected}
                    disabled={disabled}
                    onClick={() => !selected && onChange(value)}
                    className={clsx(
                        "flex items-center gap-1.5 px-3 py-1 text-sm rounded transition-colors duration-150 disabled:opacity-60",
                        selected ? "bg-card text-text-primary shadow-sm" : "text-text-secondary hover:text-text-primary",
                    )}
                >
                    <Icon size={13} /> {label}
                </button>
            );
        })}
    </div>
);

export default VisibilityToggle;
