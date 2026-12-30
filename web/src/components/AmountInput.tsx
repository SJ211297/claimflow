interface Props {
  id: string;
  value: number;
  onChange: (value: number) => void;
  invalid: boolean;
}

/** 금액을 천 단위로 끊어 보여 준다. 설명은 `${id}-help`인 요소에 적는다. */
export function AmountInput({ id, value, onChange, invalid }: Props) {
  return (
    <input
      id={id}
      className="num"
      inputMode="numeric"
      autoComplete="off"
      value={value === 0 ? '' : value.toLocaleString('ko-KR')}
      onChange={(e) => onChange(Number(e.target.value.replace(/\D/g, '').slice(0, 13)))}
      aria-invalid={invalid}
      aria-describedby={`${id}-help`}
    />
  );
}
