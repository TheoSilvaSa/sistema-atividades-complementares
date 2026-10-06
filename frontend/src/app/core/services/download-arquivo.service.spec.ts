import { TestBed, fakeAsync, flush } from '@angular/core/testing';

import { DownloadArquivoService } from './download-arquivo.service';

describe('DownloadArquivoService', () => {
  it('dispara o download com o nome informado e libera a URL do blob depois', fakeAsync(() => {
    const service = TestBed.inject(DownloadArquivoService);
    const blob = new Blob(['%PDF-'], { type: 'application/pdf' });
    spyOn(URL, 'createObjectURL').and.returnValue('blob:extrato');
    const revoke = spyOn(URL, 'revokeObjectURL');
    let linkClicado: HTMLAnchorElement | undefined;
    spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
      linkClicado = this;
    });

    service.salvar(blob, 'extrato-2024001-20261006.pdf');

    expect(URL.createObjectURL).toHaveBeenCalledOnceWith(blob);
    expect(linkClicado?.download).toBe('extrato-2024001-20261006.pdf');
    expect(linkClicado?.href).toBe('blob:extrato');
    expect(linkClicado?.isConnected).toBeFalse();
    flush();
    expect(revoke).toHaveBeenCalledOnceWith('blob:extrato');
  }));
});
