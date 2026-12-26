import { Component, Input } from '@angular/core';

const paths:Record<string,string>={
  board:'M3 5h18v16H3zM7 3v4m10-4v4M3 10h18m-14 5h3m4 0h3m-10 3h3',
  customers:'M5 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0M2 21v-2q0-5 7-5t7 5v2m0-17a4 4 0 0 1 0 8m2 3q4 1 4 6',
  technicians:'M4 14a8 8 0 0 1 5-8m6 0a8 8 0 0 1 5 8M9 10V4h6v6M2 14h20v4H2zM6 21h12',
  audit:'M2 4v6h6m-6 0a10 10 0 1 1 2 9m8-12v6l4 2',
  time:'M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M12 7v5l3 2',
  check:'M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M8 12l3 3 5-6',
  money:'M16 7h-5a2.5 2.5 0 0 0 0 5h2a2.5 2.5 0 0 1 0 5H8m4-13v3m0 10v3M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0',
  plus:'M4 12h16M12 4v16', next:'M9 6l6 6-6 6', search:'M3 10a7 7 0 1 0 14 0a7 7 0 1 0-14 0m12 5 6 6',
  globe:'M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0M2 12h20M12 2q-9 10 0 20q9-10 0-20',
  print:'M6 8V3h12v5M6 18H2V8h20v10h-4M6 14h12v8H6z',
  sync:'M3 11a9 9 0 0 1 17-3m1-5v6h-6M21 13a9 9 0 0 1-17 3m-1 5v-6h6'
};
@Component({
  selector:'desk-icon',
  template:`<svg aria-hidden="true" width="19" height="19" viewBox="0 0 24 24" fill="none"
    stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
    <path [attr.d]="paths[name]"></path></svg>`
})
export class Icon {
  @Input({required:true}) name!:string;
  readonly paths=paths;
}

