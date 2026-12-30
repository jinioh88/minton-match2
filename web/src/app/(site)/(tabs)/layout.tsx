import { BottomBar } from "@/components/PageLayout";
import { TabBar } from "@/features/shell/TabBar";

export default function TabsLayout({ children }: { children: React.ReactNode }) {
  return (
    <>
      {children}
      <BottomBar>
        <TabBar />
      </BottomBar>
    </>
  );
}
