import type { Metadata, Viewport } from "next";
import { headers } from "next/headers";
import { Geist, Geist_Mono } from "next/font/google";
import { ThemeProvider } from "@/components/theme-provider";
import "./globals.css";

const geistSans = Geist({
  variable: "--font-sans",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

const DESCRIPTION =
  "AI-powered operations platform for a solar energy company: live monitoring, anomaly detection, " +
  "a 3D digital twin, maintenance workflow and an AI assistant.";

export async function generateMetadata(): Promise<Metadata> {
  // Link previews (LinkedIn, WhatsApp, X) need absolute URLs. The address comes from the request
  // itself (Caddy sends X-Forwarded-Host/-Proto), so it works on any domain without extra settings.
  const requestHeaders = await headers();
  const host = requestHeaders.get("x-forwarded-host") ?? requestHeaders.get("host") ?? "localhost:3000";
  const protocol = requestHeaders.get("x-forwarded-proto") ?? (host.startsWith("localhost") ? "http" : "https");

  return {
    metadataBase: new URL(`${protocol}://${host}`),
    // a page can set its own title, shown as "Alerts · SolarVision AI"
    title: { default: "SolarVision AI", template: "%s · SolarVision AI" },
    description: DESCRIPTION,
    applicationName: "SolarVision AI",
    openGraph: {
      type: "website",
      siteName: "SolarVision AI",
      title: "SolarVision AI: AI-powered solar operations",
      description: DESCRIPTION,
      images: [
        {
          url: "/og-image.png",
          width: 1200,
          height: 630,
          alt: "SolarVision AI dashboard with live energy flow and site health",
        },
      ],
    },
    twitter: {
      card: "summary_large_image",
      title: "SolarVision AI: AI-powered solar operations",
      description: DESCRIPTION,
      images: ["/og-image.png"],
    },
  };
}

export const viewport: Viewport = {
  // colour of the browser bar on phones
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#ffffff" },
    { media: "(prefers-color-scheme: dark)", color: "#0a0a0a" },
  ],
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      suppressHydrationWarning
      className={`${geistSans.variable} ${geistMono.variable} h-full antialiased`}
    >
      <body className="min-h-full flex flex-col">
        <ThemeProvider
          attribute="class"
          defaultTheme="system"
          enableSystem
          disableTransitionOnChange
        >
          {children}
        </ThemeProvider>
      </body>
    </html>
  );
}
