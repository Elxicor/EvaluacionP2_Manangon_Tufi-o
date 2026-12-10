import { Injectable, Logger, NestMiddleware } from '@nestjs/common';

import { NextFunction, Request, Response } from 'express';

import { randomUUID } from 'node:crypto';

type RequestWithId = Request & {
  requestId?: string;
};

@Injectable()
export class RequestIdMiddleware implements NestMiddleware {
  private readonly logger = new Logger('Acceso');

  use(req: RequestWithId, res: Response, next: NextFunction): void {
    const received = req.header('x-request-id');

    const isValid = received && /^[A-Za-z0-9._-]{1,64}$/.test(received);

    const requestId = isValid ? received : randomUUID();

    req.requestId = requestId;

    res.setHeader('X-Request-Id', requestId);

    // Sin query string: puede llevar códigos de OAuth.
    const path = req.originalUrl.split('?')[0];
    if (!path.endsWith('/health')) {
      res.on('finish', () =>
        this.logger.log(`requestId=${requestId} ${req.method} ${path} status=${res.statusCode}`),
      );
    }

    next();
  }
}
