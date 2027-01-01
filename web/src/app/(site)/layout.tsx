import { ToastProvider } from "@/components/AppToast";
import { SessionProvider } from "@/features/auth/session";
import { DraftKeeper } from "@/features/meetup/DraftKeeper";
import styles from "@/features/shell/shell.module.css";

export default function SiteLayout({ children }: { children: React.ReactNode }) {
  return (
    <SessionProvider>
      <DraftKeeper />
      <ToastProvider>
        <div className={styles.frame}>{children}</div>
      </ToastProvider>
    </SessionProvider>
  );
}
