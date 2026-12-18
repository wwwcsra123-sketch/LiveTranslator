import type { Metadata } from "next";
import type { ReactNode } from "react";
import "@fontsource-variable/inter/index.css";
import "@fontsource-variable/noto-sans-jp/index.css";
import "./globals.css";
export const metadata: Metadata = {
  title: "LiveTranslate · Subtítulos en Android",
  description:
    "Configura subtítulos de japonés a español para LiveTranslate en Android.",
};
export default function Layout({ children }: { children: ReactNode }) {
  return (
    <html lang="es">
      <body>{children}</body>
    </html>
  );
}
