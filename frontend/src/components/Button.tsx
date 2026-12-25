import clsx from 'clsx';
import type { LucideIcon } from 'lucide-react';
import type { ComponentProps, ReactNode } from 'react';
import { Link } from 'react-router';

export type ButtonVariant = 'primary' | 'secondary' | 'quiet';

interface ButtonLook {
  variant?: ButtonVariant;
  icon?: LucideIcon;
  children: ReactNode;
}

const base =
  'inline-flex min-h-11 items-center justify-center gap-2 rounded-full px-5 py-2 text-body font-bold transition duration-300 ease-soft disabled:opacity-55 motion-safe:active:scale-[0.98]';

const variants: Record<ButtonVariant, string> = {
  primary: 'bg-action text-on-action enabled:hover:shadow-lift [a&]:hover:shadow-lift',
  secondary: 'border-[1.5px] border-current hover:bg-chip/60 disabled:hover:bg-transparent',
  quiet: 'text-muted hover:bg-chip hover:text-ink disabled:hover:bg-transparent',
};

function Content({ icon: Icon, children }: Pick<ButtonLook, 'icon' | 'children'>) {
  return (
    <>
      {Icon && <Icon className="size-5 shrink-0" aria-hidden />}
      {children}
    </>
  );
}

export function Button({
  variant = 'primary',
  icon,
  children,
  className,
  type = 'button',
  ...rest
}: ButtonLook & ComponentProps<'button'>) {
  return (
    <button type={type} className={clsx(base, variants[variant], className)} {...rest}>
      <Content icon={icon}>{children}</Content>
    </button>
  );
}

/** For navigation. It looks like a button but remains a real link. */
export function ButtonLink({
  variant = 'primary',
  icon,
  children,
  className,
  ...rest
}: ButtonLook & ComponentProps<typeof Link>) {
  return (
    <Link className={clsx(base, variants[variant], className)} {...rest}>
      <Content icon={icon}>{children}</Content>
    </Link>
  );
}

interface IconButtonProps extends Omit<ComponentProps<'button'>, 'aria-label' | 'children'> {
  icon: LucideIcon;
  /** Read by screen readers, because the button shows no words. */
  label: string;
}

export function IconButton({
  icon: Icon,
  label,
  className,
  type = 'button',
  ...rest
}: IconButtonProps) {
  return (
    <button
      type={type}
      aria-label={label}
      className={clsx(
        'grid size-11 shrink-0 place-items-center rounded-full border border-line bg-card text-ink shadow-card transition duration-300 ease-soft hover:shadow-lift',
        className,
      )}
      {...rest}
    >
      <Icon className="size-5" aria-hidden />
    </button>
  );
}
