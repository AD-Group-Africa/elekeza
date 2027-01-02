export type PlantPart = 'roots' | 'stem' | 'leaves';

/** The sample lesson's picture. With `focus`, the other parts fade so one thing stands out. */
export function PlantPicture({ focus, className }: { focus?: PlantPart; className?: string }) {
  const show = (part: PlantPart) => ({ opacity: !focus || focus === part ? 1 : 0.28 });
  return (
    <svg
      viewBox="0 0 360 230"
      className={className}
      role="img"
      aria-label="A bean plant: roots in the soil, a stem, and leaves in the sun"
    >
      <rect width="360" height="230" style={{ fill: 'var(--sky)' }} />
      <circle cx="302" cy="46" r="24" style={{ fill: 'var(--sun)', ...show('leaves') }} />
      <path d="M-600 148 H0 Q90 136 180 146 T360 142 H960 V230 H-600Z" style={{ fill: 'var(--soil)' }} />
      <path
        d="M-600 148 H0 Q90 136 180 146 T360 142 H960 V153 H360 Q270 147 180 157 T0 159 H-600Z"
        style={{ fill: 'var(--soil-top)' }}
      />
      <g style={show('roots')} fill="none" strokeLinecap="round">
        <g style={{ stroke: 'var(--root)' }} strokeWidth="4.5">
          <path d="M180 147 C180 172 182 190 178 214" />
          <path d="M180 156 C160 166 146 172 132 192" />
          <path d="M180 160 C202 168 214 178 230 194" />
          <path d="M179 178 C164 186 158 196 154 210" strokeWidth="3" />
          <path d="M181 182 C194 190 200 200 204 212" strokeWidth="3" />
        </g>
        <g style={{ fill: 'var(--water)' }}>
          {[
            [108, 176],
            [122, 210],
            [250, 180],
            [238, 212],
          ].map(([x, y]) => (
            <path key={x} d={`M${x} ${y - 11} c5 7 8 10 8 14 a8 8 0 0 1 -16 0 c0 -4 3 -7 8 -14Z`} />
          ))}
        </g>
      </g>
      <g style={show('stem')} fill="none" strokeLinecap="round">
        <path d="M180 149 C176 118 186 92 180 52" style={{ stroke: 'var(--stem)' }} strokeWidth="9" />
        <path d="M183 146 C180 118 189 92 183 56" style={{ stroke: 'var(--leaf-light)' }} strokeWidth="2" />
      </g>
      <g style={show('leaves')}>
        <g style={{ fill: 'var(--leaf)' }}>
          <path d="M180 110 C148 112 120 98 104 70 C140 64 170 80 180 110Z" />
          <path d="M182 92 C210 94 242 80 256 52 C220 46 190 62 182 92Z" />
          <path d="M180 58 C164 50 158 34 162 14 C182 22 190 40 180 58Z" />
        </g>
        <g fill="none" style={{ stroke: 'var(--leaf-light)' }} strokeWidth="2.5" strokeLinecap="round">
          <path d="M176 106 C152 100 132 88 114 75" />
          <path d="M186 88 C208 80 228 70 246 57" />
          <path d="M179 52 C174 42 169 32 166 22" />
        </g>
      </g>
    </svg>
  );
}
