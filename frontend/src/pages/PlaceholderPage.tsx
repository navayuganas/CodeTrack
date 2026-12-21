type PlaceholderPageProps = {
  description: string
}

export function PlaceholderPage({ description }: PlaceholderPageProps) {
  return (
    <section className="mx-auto max-w-5xl rounded-2xl border border-dashed border-slate-300 bg-white p-8">
      <h2 className="text-lg font-semibold text-slate-950">Ready for the next phase</h2>
      <p className="mt-2 max-w-xl text-sm leading-6 text-slate-600">{description}</p>
    </section>
  )
}
