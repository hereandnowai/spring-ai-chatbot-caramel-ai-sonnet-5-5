import { type ComponentProps, memo, useEffect, useState } from 'react';
import ReactMarkdown, { type Components, type ExtraProps, type Options } from 'react-markdown';
import remarkGfm from 'remark-gfm';

/** The only link schemes that are clickable. Stricter than the library default. */
const SAFE_LINK = /^(https?:|mailto:)/i;

type CopyState = 'idle' | 'copied' | 'failed';

const COPY_LABELS: Record<CopyState, string> = {
  idle: 'Copy',
  copied: 'Copied',
  failed: 'Copy failed',
};

/** How long the outcome of a copy stays on the button. */
const COPY_RESET_MS = 2000;

type ParsedElement = NonNullable<ExtraProps['node']>;

/** All the text inside a parsed element. */
function textOf(node: ParsedElement | ParsedElement['children'][number]): string {
  if (node.type === 'text') {
    return node.value;
  }
  return node.type === 'element' ? node.children.map(textOf).join('') : '';
}

/** A code block with a button that copies exactly the block's code. */
function CodeBlock({ node, children }: ComponentProps<'pre'> & ExtraProps) {
  const [copyState, setCopyState] = useState<CopyState>('idle');

  useEffect(() => {
    if (copyState === 'idle') {
      return;
    }
    const timer = setTimeout(() => setCopyState('idle'), COPY_RESET_MS);
    return () => clearTimeout(timer);
  }, [copyState]);

  async function copy() {
    // The parser ends the block with one newline that is not part of the code.
    const code = node ? textOf(node).replace(/\n$/, '') : '';
    try {
      await navigator.clipboard.writeText(code);
      setCopyState('copied');
    } catch {
      // Refused, or no clipboard at all (an insecure origin). The code stays selectable.
      setCopyState('failed');
    }
  }

  return (
    <div className="code-block">
      <button type="button" onClick={copy}>
        <span aria-live="polite">{COPY_LABELS[copyState]}</span>
      </button>
      <pre tabIndex={0}>{children}</pre>
    </div>
  );
}

// Module level, so the renderers keep their identity while a reply streams. A new identity would
// remount them on every token.
const REMARK_PLUGINS: Options['remarkPlugins'] = [
  // Single tildes stay as typed: "~100 ms to ~200 ms" is not struck through.
  [remarkGfm, { singleTilde: false }],
];

const COMPONENTS: Components = {
  // Any other link is its text only. A new tab leaves the chat as it is.
  a: ({ href, title, children }) =>
    href && SAFE_LINK.test(href) ? (
      <a href={href} title={title} target="_blank" rel="noopener noreferrer">
        {children}
      </a>
    ) : (
      <>{children}</>
    ),
  // No image element, so model output cannot make the browser request anything.
  img: ({ alt }) => <>{alt}</>,
  pre: CodeBlock,
  // A wide table scrolls inside the bubble, and the keyboard can reach it to do so.
  table: ({ children }) => (
    <div className="markdown__table" role="region" aria-label="Table" tabIndex={0}>
      <table>{children}</table>
    </div>
  ),
};

/**
 * An assistant answer as formatted Markdown (contracts/ui-reply-rendering.md). It renders to React
 * elements only, so model output cannot inject markup: raw HTML is shown as text. Memoised, so
 * earlier replies are not parsed again on each token of a new one.
 */
export const MarkdownContent = memo(function MarkdownContent({ text }: { text: string }) {
  return (
    <div className="markdown">
      <ReactMarkdown remarkPlugins={REMARK_PLUGINS} components={COMPONENTS}>
        {text}
      </ReactMarkdown>
    </div>
  );
});
